package kr.echoturtle.monolithicapp.chatmedia.photo.application;

import kr.echoturtle.monolithicapp.chatmedia.error.ChatErrorCode;
import kr.echoturtle.monolithicapp.chatmedia.photo.api.dto.PhotoResponse;
import kr.echoturtle.monolithicapp.chatmedia.photo.domain.Photo;
import kr.echoturtle.monolithicapp.chatmedia.photo.domain.TrashPhoto;
import kr.echoturtle.monolithicapp.chatmedia.photo.event.PhotoConfirmedEvent;
import kr.echoturtle.monolithicapp.chatmedia.photo.infrastructure.persistence.PhotoRepository;
import kr.echoturtle.monolithicapp.chatmedia.photo.infrastructure.persistence.TrashPhotoRepository;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.common.persistence.UuidV7Generator;
import kr.echoturtle.monolithicapp.common.trash.TrashReportType;
import kr.echoturtle.monolithicapp.user.application.UserService;
import kr.echoturtle.monolithicapp.user.dto.UserResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * 사진 업로드 확정 서비스.
 *
 * <p>클라이언트가 S3에 직접 업로드 완료 후 호출한다.
 * objectKey 매칭 검증으로 타인의 presign URL 도용을 방지하며,
 * Photo.confirmed=true 저장 후 {@link PhotoConfirmedEvent}를 발행한다.
 * 시민이 입력한 {@code trashType}으로 종류별 사진 link({@link TrashPhoto})를 함께 적재한다.
 * MongoDB @Transactional 미적용 — 단일 Document 조작이며 at-least-once 이벤트 발행으로 보상 처리한다.</p>
 *
 * @since 2026-04-23
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PhotoConfirmService {

    private final PhotoRepository photoRepository;
    private final TrashPhotoRepository trashPhotoRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final PhotoUrlAssembler photoUrlAssembler;
    private final UserService userService;
    private final UuidV7Generator uuidV7Generator;

    /**
     * 사진 업로드를 확정하고 종류별 link를 적재한 뒤 확정 이벤트를 발행한다.
     *
     * <p>uploaderId와 objectKey를 함께 검증하여 타인의 presign 결과를 도용할 수 없도록 한다.
     * fetch된 photo.id와 path 파라미터 photoId가 일치하는지 추가 검증하여 ID 조작을 차단한다.
     * 이미 confirmed=true인 경우 멱등성을 위해 예외 없이 현재 상태를 반환하며 추가 link를 생성하지 않는다.</p>
     *
     * @param raidId     사진이 속한 레이드 ID
     * @param photoId    확정할 사진 ID (path 파라미터)
     * @param uploaderId 업로더 사용자 ID (SecurityContext에서 추출)
     * @param objectKey  확정할 S3 객체 키
     * @param trashType  사용자가 선택한 쓰레기 종류 (9종 enum, 필수)
     * @return 확정된 사진 응답 DTO
     * @throws BusinessException objectKey 매칭 실패 시 ({@link ChatErrorCode#PHOTO_CONFIRM_NOT_FOUND}),
     *                           photoId 불일치 시 ({@link ChatErrorCode#PHOTO_ID_MISMATCH})
     * @since 2026-04-23
     */
    public PhotoResponse confirm(
            final UUID raidId,
            final UUID photoId,
            final UUID uploaderId,
            final String objectKey,
            final TrashReportType trashType
    ) {
        Objects.requireNonNull(raidId, "raidId는 필수입니다");
        Objects.requireNonNull(photoId, "photoId는 필수입니다");
        Objects.requireNonNull(uploaderId, "uploaderId는 필수입니다");
        Objects.requireNonNull(objectKey, "objectKey는 필수입니다");
        Objects.requireNonNull(trashType, "trashType은 필수입니다");

        final Photo photo = this.photoRepository.findByRaidIdAndUploaderIdAndObjectKey(raidId, uploaderId, objectKey)
                .orElseThrow(() -> new BusinessException(ChatErrorCode.PHOTO_CONFIRM_NOT_FOUND));

        if (!photo.getId().equals(photoId.toString())) {
            throw new BusinessException(ChatErrorCode.PHOTO_ID_MISMATCH);
        }

        if (photo.isConfirmed()) {
            log.debug("이미 확정된 사진 — photoId={}, uploaderId={}", photo.getId(), uploaderId);
            return toResponse(raidId, photo);
        }

        photo.confirm();
        final Photo saved = this.photoRepository.save(photo);

        final TrashPhoto link = TrashPhoto.create(
                this.uuidV7Generator.next().toString(),
                raidId,
                saved.getId(),
                trashType,
                null,
                null
        );
        this.trashPhotoRepository.save(link);

        this.eventPublisher.publishEvent(new PhotoConfirmedEvent(
                saved.getId(),
                saved.getRaidId(),
                saved.getUploaderId(),
                saved.getObjectKey(),
                Instant.now()
        ));

        log.debug("사진 확정 + 종류별 link 적재 — photoId={}, raidId={}, trashType={}, linkId={}",
                saved.getId(), raidId, trashType, link.getId());
        return toResponse(raidId, saved);
    }

    /**
     * Photo 도메인 객체를 외부 응답 DTO로 변환한다.
     *
     * @param raidId 사진이 속한 레이드 ID
     * @param photo  변환할 사진 도메인 객체
     * @return 외부 응답 DTO
     * @since 2026-04-26
     */
    private PhotoResponse toResponse(final UUID raidId, final Photo photo) {
        final String imageUrl = this.photoUrlAssembler.assemble(raidId, UUID.fromString(photo.getId()));
        final UserResponse uploader = this.userService.findById(photo.getUploaderId());
        return PhotoResponse.from(photo, imageUrl, uploader, true);
    }
}
