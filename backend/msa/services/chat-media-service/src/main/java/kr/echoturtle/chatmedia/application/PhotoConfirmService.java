package kr.echoturtle.chatmedia.application;

import kr.echoturtle.chatmedia.domain.Photo;
import kr.echoturtle.chatmedia.error.ChatMediaErrorCode;
import kr.echoturtle.chatmedia.infrastructure.kafka.ChatMediaEventPublisher;
import kr.echoturtle.chatmedia.infrastructure.persistence.PhotoRepository;
import kr.echoturtle.common.web.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;
import java.util.UUID;

/**
 * 사진 업로드 확정 서비스.
 *
 * <p>클라이언트가 S3 직접 업로드 완료 후 호출한다.
 * {@code Photo.confirmed=true} 로 변경한 뒤 같은 트랜잭션 안에서
 * {@link ChatMediaEventPublisher#publishPhotoConfirmed} 를 통해 outbox INSERT 까지 원자적으로 처리한다.</p>
 *
 * <p>본 서비스는 일반 활동 사진의 확정만 담당한다.
 * 쓰레기 종류별 link({@code trash_photos}) 생성은 처리하지 않으며,
 * 쓰레기 증빙 사진의 분류/적재는 IoT/수거 이벤트 writer path 의 책임이다 (monolithic parity).</p>
 *
 * <h3>멱등성 정책</h3>
 * <ul>
 *   <li>이미 {@code confirmed=true} 인 경우 예외 없이 현재 상태를 반환하며 이벤트를 재발행하지 않는다.</li>
 *   <li>{@code objectKey} 매칭 실패 시 {@link ChatMediaErrorCode#PHOTO_CONFIRM_NOT_FOUND}.</li>
 *   <li>{@code photoId} 불일치 시 {@link ChatMediaErrorCode#PHOTO_ID_MISMATCH}.</li>
 * </ul>
 *
 * @since 2026-05-12
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PhotoConfirmService {

    private final PhotoRepository photoRepository;
    private final ChatMediaEventPublisher eventPublisher;

    /**
     * 사진 업로드를 확정하고 확정 이벤트를 발행한다.
     *
     * <p>uploaderId 와 objectKey 를 함께 조회 조건으로 사용하여 타인의 presign 결과 도용을 차단한다.
     * fetch 된 photo.id 와 path 파라미터 photoId 가 일치하는지 추가 검증하여 ID 조작을 차단한다.
     * {@code raidId} 불일치는 별도 단언 없이
     * {@link PhotoRepository#findByRaidIdAndUploaderIdAndObjectKey} 결과 부재로 흡수되어
     * {@link ChatMediaErrorCode#PHOTO_CONFIRM_NOT_FOUND} 로 처리된다.</p>
     *
     * @param raidId     사진이 속한 레이드 ID
     * @param photoId    확정할 사진 ID (path 파라미터)
     * @param uploaderId 업로더 사용자 ID (소유권 검증용)
     * @param objectKey  S3 객체 키 (소유권 검증용)
     * @return 확정된 Photo 도메인 객체
     * @throws BusinessException objectKey 매칭 실패 시 ({@link ChatMediaErrorCode#PHOTO_CONFIRM_NOT_FOUND}),
     *                           photoId 불일치 시 ({@link ChatMediaErrorCode#PHOTO_ID_MISMATCH})
     * @throws org.springframework.transaction.IllegalTransactionStateException outbox publish 시 트랜잭션 없는 경우 (내부 오류)
     * @since 2026-05-12
     */
    @Transactional
    public Photo confirm(
            final UUID raidId,
            final UUID photoId,
            final UUID uploaderId,
            final String objectKey
    ) {
        Objects.requireNonNull(raidId, "raidId는 필수입니다");
        Objects.requireNonNull(photoId, "photoId는 필수입니다");
        Objects.requireNonNull(uploaderId, "uploaderId는 필수입니다");
        Objects.requireNonNull(objectKey, "objectKey는 필수입니다");

        final Photo photo = this.photoRepository.findByRaidIdAndUploaderIdAndObjectKey(raidId, uploaderId, objectKey)
                .orElseThrow(() -> new BusinessException(ChatMediaErrorCode.PHOTO_CONFIRM_NOT_FOUND));

        if (!photo.isActive()) {
            throw new BusinessException(ChatMediaErrorCode.PHOTO_CONFIRM_NOT_FOUND);
        }

        if (!photo.getId().equals(photoId.toString())) {
            throw new BusinessException(ChatMediaErrorCode.PHOTO_ID_MISMATCH);
        }

        if (photo.isConfirmed()) {
            log.debug("이미 확정된 사진 — photoId={}, uploaderId={} (멱등 반환)", photo.getId(), uploaderId);
            return photo;
        }

        photo.confirm();
        final Photo saved = this.photoRepository.save(photo);

        this.eventPublisher.publishPhotoConfirmed(saved);

        log.debug("사진 확정 — photoId={}, raidId={}", saved.getId(), raidId);
        return saved;
    }
}
