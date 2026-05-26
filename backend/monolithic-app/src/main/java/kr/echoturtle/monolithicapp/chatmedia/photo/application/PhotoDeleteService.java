package kr.echoturtle.monolithicapp.chatmedia.photo.application;

import kr.echoturtle.monolithicapp.chatmedia.error.ChatErrorCode;
import kr.echoturtle.monolithicapp.chatmedia.photo.domain.Photo;
import kr.echoturtle.monolithicapp.chatmedia.photo.infrastructure.persistence.PhotoRepository;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.engagement.domain.Raid;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.RaidRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;
import java.util.UUID;

/**
 * 사진 삭제 서비스.
 *
 * <p>업로더, 레이드 주최자, ADMIN, SUPER_ADMIN만 삭제할 수 있다.</p>
 *
 * <p>2026-05 Phase 8-B-2: S3 deleteObject 를 폐기하고 호스트 디스크
 * ({@code chat-media.storage.path}) 의 파일을 직접 삭제하는 패턴으로 전환됨.
 * 권한 검증 로직은 그대로 유지된다.</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PhotoDeleteService {

    private final PhotoRepository photoRepository;
    private final RaidRepository raidRepository;
    private final ChatMediaStorageService chatMediaStorageService;

    /**
     * 레이드 사진을 삭제한다.
     *
     * <p>다음 권한자만 삭제할 수 있다.</p>
     * <ul>
     *   <li>업로더 본인 ({@code photo.uploaderId == requesterId})</li>
     *   <li>레이드 주최자 ({@code raid.creatorId == requesterId})</li>
     *   <li>{@code ADMIN} 또는 {@code SUPER_ADMIN} 역할</li>
     * </ul>
     *
     * <p>삭제는 metadata hard delete + 디스크 파일 삭제 시도 순서로 동작한다.
     * 디스크 파일 삭제가 실패해도 metadata 삭제는 계속 진행한다 (orphan 파일 허용 — 별도 prune 잡).</p>
     *
     * @param raidId        사진이 속한 레이드 ID. {@code null} 금지
     * @param photoId       삭제할 사진 ID. {@code null} 금지
     * @param requesterId   삭제 요청자 사용자 ID. {@code null} 금지
     * @param requesterRole 요청자 역할 문자열. {@code null} 허용
     * @throws NullPointerException raidId/photoId/requesterId 가 {@code null} 인 경우
     * @throws BusinessException 사진을 찾을 수 없거나({@code CHAT_012}), 레이드를 찾을 수 없거나({@code CHAT_001}), 삭제 권한이 없는 경우({@code CHAT_016})
     * @since 2026-05-08
     */
    @Transactional
    public void delete(final UUID raidId, final UUID photoId, final UUID requesterId, final String requesterRole) {
        Objects.requireNonNull(raidId, "raidId는 필수입니다");
        Objects.requireNonNull(photoId, "photoId는 필수입니다");
        Objects.requireNonNull(requesterId, "requesterId는 필수입니다");

        final Photo photo = this.photoRepository.findByRaidIdAndId(raidId, photoId.toString())
                .orElseThrow(() -> new BusinessException(ChatErrorCode.PHOTO_NOT_FOUND));
        final Raid raid = this.raidRepository.findById(raidId)
                .orElseThrow(() -> new BusinessException(ChatErrorCode.CHAT_RAID_NOT_FOUND));

        if (!canDelete(photo, raid, requesterId, requesterRole)) {
            throw new BusinessException(ChatErrorCode.PHOTO_DELETE_FORBIDDEN);
        }

        deleteFileQuietly(photo.getObjectKey(), photoId);
        this.photoRepository.delete(photo);
        log.debug("사진 삭제 완료 - raidId={}, photoId={}, requesterId={}", raidId, photoId, requesterId);
    }

    private boolean canDelete(final Photo photo, final Raid raid, final UUID requesterId, final String requesterRole) {
        return requesterId.equals(photo.getUploaderId())
                || requesterId.equals(raid.getCreatorId())
                || "ADMIN".equals(requesterRole)
                || "SUPER_ADMIN".equals(requesterRole);
    }

    /**
     * 디스크 파일을 삭제 시도한다. 실패해도 호출 측의 metadata 삭제는 계속 진행한다.
     *
     * <p>{@link ChatMediaStorageService#deleteQuietly(String)} 자체가 IO 예외를 흡수하지만,
     * path traversal 등 입력 검증 단계에서 {@link ChatMediaValidationException} 이 던져질 수 있다.
     * DB 에 정상 저장된 key 가 손상되어 있다면 운영 이슈이므로 metadata 삭제 자체를 막지 않고 warn 으로 처리.</p>
     */
    private void deleteFileQuietly(final String objectKey, final UUID photoId) {
        try {
            final boolean removed = this.chatMediaStorageService.deleteQuietly(objectKey);
            if (!removed) {
                log.debug("사진 파일이 디스크에 없거나 IO 실패. metadata 삭제는 계속 진행합니다. photoId={}, objectKey={}",
                        photoId, objectKey);
            }
        } catch (final RuntimeException ex) {
            log.warn("사진 파일 삭제 중 예외 발생. metadata 삭제는 계속 진행합니다. photoId={}, objectKey={}",
                    photoId, objectKey, ex);
        }
    }
}
