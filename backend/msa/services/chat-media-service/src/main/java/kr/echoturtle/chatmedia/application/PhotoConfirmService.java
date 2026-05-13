package kr.echoturtle.chatmedia.application;

import kr.echoturtle.chatmedia.domain.Photo;
import kr.echoturtle.chatmedia.domain.TrashPhoto;
import kr.echoturtle.chatmedia.domain.TrashType;
import kr.echoturtle.chatmedia.error.ChatMediaErrorCode;
import kr.echoturtle.chatmedia.infrastructure.kafka.ChatMediaEventPublisher;
import kr.echoturtle.chatmedia.infrastructure.persistence.PhotoRepository;
import kr.echoturtle.chatmedia.infrastructure.persistence.TrashPhotoRepository;
import kr.echoturtle.common.domain.UuidV7Generator;
import kr.echoturtle.common.web.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * 사진 쓰레기 종류 link 확정 서비스.
 *
 * <p>클라이언트가 S3 업로드 완료 후 쓰레기 종류({@link TrashType}) 를 지정하여 확정하는 UseCase 를 담당한다.
 * 확정 시 {@code Photo.confirmed=true} 로 변경하고 {@link TrashPhoto} link 를 저장한다.
 * 같은 JPA transaction 안에서 {@link ChatMediaEventPublisher#publishPhotoConfirmed} 를 호출해
 * outbox INSERT 까지 원자적으로 처리한다.</p>
 *
 * <h3>멱등성 정책</h3>
 * <ul>
 *   <li>같은 trashType 으로 재확정 요청: 기존 link 를 그대로 반환 (추가 저장 없음).</li>
 *   <li>동시 confirm 으로 unique index 충돌 발생: 기존 link 를 재조회해 같은 trashType 이면 멱등 처리.</li>
 *   <li>다른 trashType 으로 재확정: 의미론적 충돌 — {@link ChatMediaErrorCode#PHOTO_CONFIRM_TRASH_TYPE_CONFLICT} 발생.</li>
 * </ul>
 *
 * <p>쓰기 메서드는 {@link Transactional} 로 PostgreSQL JPA transaction 을 시작한다.
 * Mongo write 원자성은 {@code @Transactional} 로 보장되지 않으며 duplicate key 재조회 보상 로직과
 * unique compound index 가 멱등성과 trashType 충돌 정책을 책임진다.</p>
 *
 * @since 2026-05-12
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PhotoConfirmService {

    private final PhotoRepository photoRepository;
    private final TrashPhotoRepository trashPhotoRepository;
    private final UuidV7Generator uuidV7Generator;
    private final ChatMediaEventPublisher eventPublisher;

    /**
     * 사진 업로드를 쓰레기 종류와 함께 확정하고 TrashPhoto link 를 저장한다.
     *
     * <p>이미 confirmed 이고 같은 trashType 이면 멱등 처리한다.
     * 이미 confirmed 이고 다른 trashType 이면 409 충돌 예외를 발생시킨다.
     * concurrent duplicate confirm 은 unique index {@code DuplicateKeyException} 으로 처리된다.</p>
     *
     * @param raidId     사진이 속한 레이드 ID
     * @param photoId    확정할 사진 ID (UUIDv7 문자열)
     * @param uploaderId 업로더 사용자 ID (소유권 검증용)
     * @param objectKey  S3 객체 키 (소유권 검증용)
     * @param trashType  사진 쓰레기 종류
     * @return 확정된 Photo 도메인 객체
     * @throws BusinessException objectKey 매칭 실패 시 ({@link ChatMediaErrorCode#PHOTO_CONFIRM_NOT_FOUND}),
     *                           photoId 불일치 시 ({@link ChatMediaErrorCode#PHOTO_ID_MISMATCH}),
     *                           다른 trashType 으로 재확정 시 ({@link ChatMediaErrorCode#PHOTO_CONFIRM_TRASH_TYPE_CONFLICT})
     * @throws IllegalArgumentException trashType 이 null 인 경우
     * @throws org.springframework.transaction.IllegalTransactionStateException outbox publish 시 트랜잭션 없는 경우 (내부 오류)
     * @since 2026-05-12
     */
    @Transactional
    public Photo confirm(
            final UUID raidId,
            final UUID photoId,
            final UUID uploaderId,
            final String objectKey,
            final TrashType trashType
    ) {
        Objects.requireNonNull(raidId, "raidId는 필수입니다");
        Objects.requireNonNull(photoId, "photoId는 필수입니다");
        Objects.requireNonNull(uploaderId, "uploaderId는 필수입니다");
        Objects.requireNonNull(objectKey, "objectKey는 필수입니다");
        if (trashType == null) {
            throw new IllegalArgumentException("trashType은 필수입니다");
        }

        final Photo photo = this.photoRepository.findByRaidIdAndUploaderIdAndObjectKey(raidId, uploaderId, objectKey)
                .orElseThrow(() -> new BusinessException(ChatMediaErrorCode.PHOTO_CONFIRM_NOT_FOUND));

        if (!photo.isActive()) {
            throw new BusinessException(ChatMediaErrorCode.PHOTO_CONFIRM_NOT_FOUND);
        }

        if (!photo.getId().equals(photoId.toString())) {
            throw new BusinessException(ChatMediaErrorCode.PHOTO_ID_MISMATCH);
        }

        if (photo.isConfirmed()) {
            return handleAlreadyConfirmed(photo, raidId, trashType);
        }

        photo.confirm();
        final Photo saved = this.photoRepository.save(photo);

        saveTrashPhotoLink(raidId, saved.getId(), trashType);
        this.eventPublisher.publishPhotoConfirmed(saved, trashType);

        log.debug("사진 쓰레기 confirm 완료 — photoId={}, raidId={}, trashType={}", saved.getId(), raidId, trashType);
        return saved;
    }

    /**
     * 이미 confirmed 인 사진에 대해 trashType 일치 여부를 확인하고 멱등 처리한다.
     *
     * @param photo     이미 confirmed 된 사진
     * @param raidId    레이드 ID
     * @param trashType 요청된 쓰레기 종류
     * @return 기존 Photo (멱등 반환)
     * @throws BusinessException trashType 충돌 시
     */
    private Photo handleAlreadyConfirmed(final Photo photo, final UUID raidId, final TrashType trashType) {
        final Optional<TrashPhoto> existingLink = this.trashPhotoRepository
                .findByRaidIdAndPhotoId(raidId, photo.getId());

        if (existingLink.isPresent()) {
            final TrashPhoto link = existingLink.get();
            if (link.getTrashType() == trashType) {
                log.debug("이미 동일 trashType 으로 확정 (멱등) — photoId={}, trashType={}", photo.getId(), trashType);
                return photo;
            }
            log.warn("trashType 충돌 — photoId={}, existing={}, requested={}", photo.getId(), link.getTrashType(), trashType);
            throw new BusinessException(ChatMediaErrorCode.PHOTO_CONFIRM_TRASH_TYPE_CONFLICT);
        }

        // link 는 없지만 confirmed 된 경우 — link 재생성 (보상 처리)
        saveTrashPhotoLink(raidId, photo.getId(), trashType);
        log.debug("이미 confirmed 이나 link 없음 — link 재생성 photoId={}", photo.getId());
        return photo;
    }

    /**
     * TrashPhoto link 를 저장한다. duplicate key 발생 시 멱등 처리한다.
     *
     * @param raidId  레이드 ID
     * @param photoId 사진 ID
     * @param trashType 쓰레기 종류
     */
    private void saveTrashPhotoLink(final UUID raidId, final String photoId, final TrashType trashType) {
        try {
            final String linkId = this.uuidV7Generator.next().toString();
            final TrashPhoto link = TrashPhoto.create(linkId, raidId, photoId, trashType, null, null);
            this.trashPhotoRepository.save(link);
        } catch (final DuplicateKeyException e) {
            final TrashPhoto existing = this.trashPhotoRepository.findByRaidIdAndPhotoId(raidId, photoId)
                    .orElseThrow(() -> new IllegalStateException(
                            "DuplicateKeyException 후 TrashPhoto link 조회 실패 — photoId=" + photoId, e));
            if (existing.getTrashType() != trashType) {
                log.warn("TrashPhoto link 중복 중 trashType 충돌 — photoId={}, existing={}, requested={}",
                        photoId, existing.getTrashType(), trashType);
                throw new BusinessException(ChatMediaErrorCode.PHOTO_CONFIRM_TRASH_TYPE_CONFLICT);
            }
            log.debug("TrashPhoto link 중복 (동일 trashType concurrent confirm) — photoId={}, 멱등 처리", photoId);
        }
    }
}
