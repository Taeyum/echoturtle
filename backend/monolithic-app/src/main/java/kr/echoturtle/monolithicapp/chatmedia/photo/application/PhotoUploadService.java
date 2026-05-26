package kr.echoturtle.monolithicapp.chatmedia.photo.application;

import kr.echoturtle.monolithicapp.chatmedia.error.ChatErrorCode;
import kr.echoturtle.monolithicapp.chatmedia.photo.api.dto.PhotoResponse;
import kr.echoturtle.monolithicapp.chatmedia.photo.application.ChatMediaStorageService.StoredChatMedia;
import kr.echoturtle.monolithicapp.chatmedia.photo.domain.Photo;
import kr.echoturtle.monolithicapp.chatmedia.photo.domain.PhotoVisibility;
import kr.echoturtle.monolithicapp.chatmedia.photo.event.PhotoConfirmedEvent;
import kr.echoturtle.monolithicapp.chatmedia.photo.infrastructure.persistence.PhotoRepository;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.common.persistence.UuidV7Generator;
import kr.echoturtle.monolithicapp.engagement.domain.Raid;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.ParticipationRepository;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.RaidRepository;
import kr.echoturtle.monolithicapp.user.application.UserService;
import kr.echoturtle.monolithicapp.user.dto.UserResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * 사진 업로드 서비스 (multipart 직접 수신 패턴).
 *
 * <p>2026-05 Phase 8-B-2: S3 presigned PUT URL 발급 → 클라이언트 직업로드 → confirm 2-단계 패턴을
 * 폐기하고, 클라이언트가 multipart/form-data 로 백엔드에 직접 업로드하는 1-단계 패턴으로 전환됨.
 * 이전의 {@code PhotoPresignService} + {@code PhotoConfirmService} 책임을 본 서비스가 통합 흡수한다.</p>
 *
 * <h2>처리 흐름</h2>
 * <ol>
 *   <li>레이드 존재 / 업로더의 raid 참여(또는 host) 여부 검증</li>
 *   <li>{@link ChatMediaStorageService#store(MultipartFile)} 로 MIME sniff + 디스크 저장</li>
 *   <li>{@link Photo#createPending} → {@link Photo#confirm()} → MongoDB 저장 (단일 step 으로 confirmed=true)</li>
 *   <li>{@link PhotoConfirmedEvent} 발행 — 후속 listener (포인트 지급 등) 가 idempotent 하게 처리</li>
 * </ol>
 *
 * <p>현재 레이드 존재 여부 검증에 {@link RaidRepository} 를 직접 참조한다.
 * 후속 cross-domain ACL 적용 후 RaidQueryService 로 교체 예정 (FU-001).</p>
 *
 * @since 2026-05
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PhotoUploadService {

    private final PhotoRepository photoRepository;
    private final RaidRepository raidRepository;
    private final ParticipationRepository participationRepository;
    private final UuidV7Generator uuidV7Generator;
    private final ChatMediaStorageService chatMediaStorageService;
    private final ApplicationEventPublisher eventPublisher;
    private final PhotoUrlAssembler photoUrlAssembler;
    private final UserService userService;

    /**
     * 멀티파트 사진을 디스크에 저장하고 {@code photos.confirmed=true} 메타데이터를 영속화한 뒤
     * {@link PhotoConfirmedEvent} 를 발행한다.
     *
     * @param raidId     사진을 업로드할 레이드 ID
     * @param uploaderId 업로더 사용자 ID
     * @param visibility 공개 범위 (PUBLIC 또는 RAID_ONLY)
     * @param file       업로드할 multipart 파일 (필드명 {@code file})
     * @return 확정된 사진 응답 DTO
     * @throws BusinessException 레이드 미존재 시 ({@link ChatErrorCode#CHAT_RAID_NOT_FOUND}),
     *                           업로더가 raid 참여자/호스트가 아닌 경우 ({@link ChatErrorCode#PHOTO_VISIBILITY_FORBIDDEN})
     * @throws ChatMediaValidationException MIME / 크기 / 빈 파일 등 검증 실패
     * @since 2026-05
     */
    public PhotoResponse upload(
            final UUID raidId,
            final UUID uploaderId,
            final PhotoVisibility visibility,
            final MultipartFile file
    ) {
        Objects.requireNonNull(raidId, "raidId는 필수입니다");
        Objects.requireNonNull(uploaderId, "uploaderId는 필수입니다");
        Objects.requireNonNull(visibility, "visibility는 필수입니다");
        Objects.requireNonNull(file, "file은 필수입니다");

        final Raid raid = this.raidRepository.findById(raidId)
                .orElseThrow(() -> new BusinessException(ChatErrorCode.CHAT_RAID_NOT_FOUND));
        validateUploadPermission(raid, uploaderId);

        // 디스크 저장 — MIME sniff / 크기 / path traversal 검증 포함
        final StoredChatMedia stored = this.chatMediaStorageService.store(file);

        // DB 메타데이터 영속 — confirmed=true 로 단일 step 처리
        final String photoId = this.uuidV7Generator.next().toString();
        final Photo photo = Photo.createPending(
                photoId, raidId, uploaderId, stored.key(), visibility, stored.contentType());
        photo.confirm();
        final Photo saved = this.photoRepository.save(photo);

        // 후속 처리 (포인트 지급 등) 트리거 — listener 는 idempotent 보장
        this.eventPublisher.publishEvent(new PhotoConfirmedEvent(
                saved.getId(),
                saved.getRaidId(),
                saved.getUploaderId(),
                saved.getObjectKey(),
                Instant.now()
        ));

        log.debug("사진 업로드 완료 — photoId={}, raidId={}, uploaderId={}, size={}B",
                saved.getId(), raidId, uploaderId, stored.fileSize());

        return toResponse(raidId, saved);
    }

    private void validateUploadPermission(final Raid raid, final UUID uploaderId) {
        final boolean isHost = uploaderId.equals(raid.getCreatorId());
        final boolean isParticipant = this.participationRepository.existsByRaidIdAndUserId(raid.getId(), uploaderId);

        if (!isHost && !isParticipant) {
            throw new BusinessException(ChatErrorCode.PHOTO_VISIBILITY_FORBIDDEN);
        }
    }

    private PhotoResponse toResponse(final UUID raidId, final Photo photo) {
        final String imageUrl = this.photoUrlAssembler.assemble(raidId, UUID.fromString(photo.getId()));
        final UserResponse uploader = this.userService.findById(photo.getUploaderId());
        return PhotoResponse.from(photo, imageUrl, uploader, true);
    }
}
