package kr.echoturtle.monolithicapp.chatmedia.photo.application;

import kr.echoturtle.monolithicapp.chatmedia.error.ChatErrorCode;
import kr.echoturtle.monolithicapp.chatmedia.photo.domain.Photo;
import kr.echoturtle.monolithicapp.chatmedia.photo.domain.PhotoVisibility;
import kr.echoturtle.monolithicapp.chatmedia.photo.infrastructure.persistence.PhotoRepository;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.crosscut.s3.S3Properties;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.ParticipationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;

import java.io.InputStream;
import java.util.Objects;
import java.util.UUID;

/**
 * 사진 binary 스트림 조회 서비스.
 *
 * <p>DB에서 사진 메타 및 권한을 검증한 후 트랜잭션 범위 밖에서 MinIO getObject 를 호출한다.
 * 외부 IO 를 트랜잭션 안에 포함하지 않기 위해 {@link #fetchPhotoMeta}로 메타 조회를 분리한다.</p>
 *
 * @since 2026-04-26
 */
@Slf4j
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class PhotoBinaryService {

    private static final String DEFAULT_CONTENT_TYPE = "application/octet-stream";

    private final PhotoRepository photoRepository;
    private final ParticipationRepository participationRepository;
    private final S3Client s3Client;
    private final S3Properties s3Properties;

    /**
     * 사진 binary 스트림 응답에 필요한 데이터 묶음.
     *
     * @param stream      MinIO 로부터 수신한 InputStream
     * @param contentType 응답에 사용할 MIME 타입
     * @param etag        ETag 헤더 값 (photoId 기반 약식)
     * @since 2026-04-26
     */
    public record PhotoBinary(InputStream stream, String contentType, String etag) {}

    /**
     * 사진 binary 스트림을 조회하여 반환한다.
     *
     * <p>DB 권한 검증은 트랜잭션 내에서 수행하고, MinIO getObject 는 트랜잭션 밖에서 호출한다.
     * visibility 가 {@link PhotoVisibility#RAID_ONLY} 인 경우 requesterId 가 레이드 참여자인지 검증한다.</p>
     *
     * @param raidId      사진이 속한 레이드 ID
     * @param photoId     조회할 사진 ID
     * @param requesterId 요청자 사용자 ID
     * @return 사진 binary 스트림, contentType, etag 묶음
     * @throws BusinessException 사진 미존재 시 ({@link ChatErrorCode#PHOTO_NOT_FOUND}),
     *                           권한 없음 시 ({@link ChatErrorCode#PHOTO_NOT_PARTICIPANT})
     * @since 2026-04-26
     */
    public PhotoBinary fetchBinary(final UUID raidId, final UUID photoId, final UUID requesterId) {
        Objects.requireNonNull(raidId, "raidId는 필수입니다");
        Objects.requireNonNull(photoId, "photoId는 필수입니다");
        Objects.requireNonNull(requesterId, "requesterId는 필수입니다");

        final PhotoMeta meta = this.fetchPhotoMeta(raidId, photoId, requesterId);
        return streamFromStorage(meta);
    }

    /**
     * DB 에서 사진 메타 및 권한을 검증하고 objectKey / contentType 을 반환한다.
     *
     * @param raidId      레이드 ID
     * @param photoId     사진 ID
     * @param requesterId 요청자 ID
     * @return 사진 메타 (objectKey, contentType, photoId)
     * @throws BusinessException 사진 미존재 또는 권한 없음 시
     * @since 2026-04-26
     */
    PhotoMeta fetchPhotoMeta(final UUID raidId, final UUID photoId, final UUID requesterId) {
        final Photo photo = this.photoRepository.findById(photoId.toString())
                .filter(p -> p.getRaidId().equals(raidId))
                .filter(Photo::isConfirmed)
                .orElseThrow(() -> new BusinessException(ChatErrorCode.PHOTO_NOT_FOUND));

        if (photo.getVisibility() == PhotoVisibility.RAID_ONLY) {
            validateParticipation(raidId, requesterId);
        }

        final String contentType = (photo.getContentType() != null && !photo.getContentType().isBlank())
                ? photo.getContentType()
                : DEFAULT_CONTENT_TYPE;

        return new PhotoMeta(photo.getObjectKey(), contentType, photoId);
    }

    /**
     * MinIO 에서 objectKey 에 해당하는 InputStream 을 가져와 {@link PhotoBinary} 로 감싼다.
     *
     * @param meta 조회할 사진 메타
     * @return PhotoBinary
     * @since 2026-04-26
     */
    private PhotoBinary streamFromStorage(final PhotoMeta meta) {
        final GetObjectRequest request = GetObjectRequest.builder()
                .bucket(this.s3Properties.bucket())
                .key(meta.objectKey())
                .build();

        final ResponseInputStream<GetObjectResponse> responseStream = this.s3Client.getObject(request);
        final String etag = "\"%s\"".formatted(meta.photoId());

        log.debug("사진 binary 스트림 조회 — photoId={}, objectKey={}", meta.photoId(), meta.objectKey());
        return new PhotoBinary(responseStream, meta.contentType(), etag);
    }

    /**
     * 레이드 참여 여부를 검증한다.
     *
     * @param raidId      레이드 ID
     * @param requesterId 검증할 사용자 ID
     * @throws BusinessException 참여자가 아닌 경우 ({@link ChatErrorCode#PHOTO_NOT_PARTICIPANT})
     * @since 2026-04-26
     */
    private void validateParticipation(final UUID raidId, final UUID requesterId) {
        if (!this.participationRepository.existsByRaidIdAndUserId(raidId, requesterId)) {
            throw new BusinessException(ChatErrorCode.PHOTO_NOT_PARTICIPANT);
        }
    }

    /**
     * 권한 검증 후 MinIO 호출에 필요한 사진 메타.
     *
     * @param objectKey   S3 객체 키
     * @param contentType MIME 타입
     * @param photoId     사진 ID
     * @since 2026-04-26
     */
    record PhotoMeta(String objectKey, String contentType, UUID photoId) {}
}
