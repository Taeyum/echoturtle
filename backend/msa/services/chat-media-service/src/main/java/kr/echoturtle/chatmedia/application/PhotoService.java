package kr.echoturtle.chatmedia.application;

import kr.echoturtle.chatmedia.domain.Photo;
import kr.echoturtle.chatmedia.domain.PhotoVisibility;
import kr.echoturtle.chatmedia.error.ChatMediaErrorCode;
import kr.echoturtle.chatmedia.infrastructure.persistence.PhotoRepository;
import kr.echoturtle.common.domain.UuidV7Generator;
import kr.echoturtle.common.web.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * 사진 도메인 애플리케이션 서비스.
 *
 * <p>사진 presign 생성·조회를 담당한다.
 * MongoDB 단일 Document 조작에 대해 Mongo 레플리카셋 환경에서의 multi-document transaction 이 필요하지 않으므로
 * {@code @Transactional} 은 명시하지 않는다.
 * 쓰기 메서드가 추가될 경우 REQUIRES_NEW 분리 여부를 별도 검토한다.</p>
 *
 * @since 2026-05-12
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PhotoService {

    private final PhotoRepository photoRepository;
    private final UuidV7Generator uuidV7Generator;

    /**
     * 지정된 레이드의 확정된 사진 목록을 커서 페이지네이션으로 조회한다.
     *
     * <p>RAID_ONLY 사진 존재 여부에 따라 가시성을 필터링한다.
     * canReadRaidOnly 가 false 이면 PUBLIC 사진만 반환한다.
     * hasNext 판정을 위해 fetchSize = pageSize + 1 건을 fetch 하며, 호출자(Controller)가 +1 을 적용해 전달한다.</p>
     *
     * @param raidId          레이드 ID
     * @param canReadRaidOnly RAID_ONLY 사진 조회 권한 여부
     * @param cursor          마지막으로 수신한 사진 ID (null 이면 첫 페이지)
     * @param fetchSize       fetch 할 건수 (pageSize + 1)
     * @return 사진 목록 (최대 fetchSize 건)
     * @since 2026-05-12
     */
    public List<Photo> listPhotos(
            final UUID raidId,
            final boolean canReadRaidOnly,
            final String cursor,
            final int fetchSize
    ) {
        Objects.requireNonNull(raidId, "raidId는 필수입니다");

        final PageRequest pageable = PageRequest.ofSize(fetchSize);

        if (canReadRaidOnly) {
            if (cursor == null) {
                return this.photoRepository.findByRaidIdAndConfirmedOrderByIdDesc(raidId, true, pageable);
            }
            return this.photoRepository.findByRaidIdAndConfirmedAndIdLessThanOrderByIdDesc(raidId, true, cursor, pageable);
        }

        if (cursor == null) {
            return this.photoRepository.findByRaidIdAndConfirmedAndVisibilityOrderByIdDesc(
                    raidId, true, PhotoVisibility.PUBLIC, pageable);
        }
        return this.photoRepository.findByRaidIdAndConfirmedAndVisibilityAndIdLessThanOrderByIdDesc(
                raidId, true, PhotoVisibility.PUBLIC, cursor, pageable);
    }

    /**
     * 레이드에 RAID_ONLY 사진이 존재하는지 확인한다.
     *
     * @param raidId 레이드 ID
     * @return RAID_ONLY 확정 사진이 하나 이상 존재하면 true
     * @since 2026-05-12
     */
    public boolean hasRaidOnlyPhoto(final UUID raidId) {
        Objects.requireNonNull(raidId, "raidId는 필수입니다");
        return this.photoRepository.existsByRaidIdAndConfirmedAndVisibility(raidId, true, PhotoVisibility.RAID_ONLY);
    }

    /**
     * 레이드 ID와 사진 ID로 단건 사진을 조회한다.
     *
     * @param raidId  레이드 ID
     * @param photoId 사진 ID (UUIDv7 문자열)
     * @return 사진 Optional
     * @since 2026-05-12
     */
    public Optional<Photo> findByRaidIdAndId(final UUID raidId, final String photoId) {
        Objects.requireNonNull(raidId, "raidId는 필수입니다");
        Objects.requireNonNull(photoId, "photoId는 필수입니다");
        return this.photoRepository.findByRaidIdAndId(raidId, photoId);
    }

    /**
     * Presign 단계에서 사진 문서를 생성하고 저장한다.
     *
     * <p>objectKey 는 서버가 생성하며 {@code raids/{raidId}/photos/{uuidv7}.{ext}} 형태를 따른다.
     * 저장된 사진은 confirmed=false 상태이며 클라이언트 업로드 완료 후 confirm 이 필요하다.</p>
     *
     * @param raidId      사진이 속한 레이드 ID
     * @param uploaderId  업로더 사용자 ID
     * @param objectKey   S3 객체 키
     * @param visibility  공개 범위
     * @param contentType 파일 MIME 타입
     * @return 저장된 Photo 도메인 객체
     * @since 2026-05-12
     */
    public Photo savePending(
            final UUID raidId,
            final UUID uploaderId,
            final String objectKey,
            final PhotoVisibility visibility,
            final String contentType
    ) {
        Objects.requireNonNull(raidId, "raidId는 필수입니다");
        Objects.requireNonNull(uploaderId, "uploaderId는 필수입니다");
        Objects.requireNonNull(objectKey, "objectKey는 필수입니다");
        Objects.requireNonNull(visibility, "visibility는 필수입니다");
        Objects.requireNonNull(contentType, "contentType은 필수입니다");

        final String photoId = this.uuidV7Generator.next().toString();
        final Photo photo = Photo.createPending(photoId, raidId, uploaderId, objectKey, visibility, contentType);

        log.debug("사진 pending 생성 — photoId={}, raidId={}", photoId, raidId);
        return this.photoRepository.save(photo);
    }

    /**
     * 소유권을 검증하여 사진을 확정한다.
     *
     * <p>raidId·uploaderId·objectKey 를 모두 검증하여 타인 presign URL 도용을 방지한다.
     * 이미 confirmed=true 이면 멱등 처리하여 현재 상태를 반환한다.</p>
     *
     * @param raidId     레이드 ID
     * @param photoId    확정할 사진 ID
     * @param uploaderId 업로더 사용자 ID
     * @param objectKey  S3 객체 키
     * @return 확정된 Photo
     * @throws BusinessException objectKey 매칭 실패 시 ({@link ChatMediaErrorCode#PHOTO_CONFIRM_NOT_FOUND}),
     *                           photoId 불일치 시 ({@link ChatMediaErrorCode#PHOTO_ID_MISMATCH})
     * @since 2026-05-12
     */
    public Photo confirmPhoto(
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
            log.debug("이미 확정된 사진 (멱등) — photoId={}", photo.getId());
            return photo;
        }

        photo.confirm();
        final Photo saved = this.photoRepository.save(photo);
        log.debug("사진 확정 — photoId={}, raidId={}", saved.getId(), raidId);
        return saved;
    }
}
