package kr.echoturtle.chatmedia.infrastructure.storage;

import kr.echoturtle.chatmedia.application.port.PhotoStoragePort;
import kr.echoturtle.chatmedia.config.ChatMediaS3Properties;
import kr.echoturtle.chatmedia.error.ChatMediaErrorCode;
import kr.echoturtle.common.web.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PresignedPutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

import java.time.Duration;
import java.time.Instant;

/**
 * AWS SDK v2 S3 기반 {@link PhotoStoragePort} 구현 어댑터.
 *
 * <p>MinIO(local) 와 AWS S3(prod) 모두 presigned PUT URL 발급과 객체 binary 스트림 조회를 지원한다.
 * SDK 예외 발생 시 도메인 에러 코드로 변환한다.</p>
 *
 * @since 2026-05-14
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class S3PhotoStorageAdapter implements PhotoStoragePort {

    private final S3Presigner s3Presigner;
    private final S3Client s3Client;
    private final ChatMediaS3Properties props;

    /**
     * S3Presigner 로 presigned PUT URL 을 발급한다.
     *
     * @param objectKey   S3 객체 키
     * @param contentType 업로드할 파일의 MIME 타입
     * @return presigned URL 과 만료 시각을 포함한 결과
     * @throws BusinessException S3Presigner 호출 실패 시 ({@link ChatMediaErrorCode#PHOTO_STORAGE_UNAVAILABLE})
     * @since 2026-05-14
     */
    @Override
    public PresignResult presignPut(final String objectKey, final String contentType) {
        try {
            final PutObjectRequest putRequest = PutObjectRequest.builder()
                    .bucket(this.props.bucket())
                    .key(objectKey)
                    .contentType(contentType)
                    .build();

            final PutObjectPresignRequest presignRequest = PutObjectPresignRequest.builder()
                    .signatureDuration(Duration.ofSeconds(this.props.expirationSeconds()))
                    .putObjectRequest(putRequest)
                    .build();

            final PresignedPutObjectRequest presigned = this.s3Presigner.presignPutObject(presignRequest);
            final Instant expiration = presigned.expiration();

            log.debug("presigned PUT URL 발급 — objectKey={}, expiration={}", objectKey, expiration);
            return new PresignResult(presigned.url().toString(), expiration);

        } catch (final Exception e) {
            log.error("S3 presigned URL 발급 실패 — objectKey={}", objectKey, e);
            throw new BusinessException(ChatMediaErrorCode.PHOTO_STORAGE_UNAVAILABLE);
        }
    }

    /**
     * S3Client 로 객체 binary 스트림을 조회한다.
     *
     * <p>S3 가 발급한 ETag 와 contentType 을 그대로 사용한다.
     * 객체 부재 시 {@link ChatMediaErrorCode#PHOTO_NOT_FOUND} 로,
     * 일반 SDK 실패 시 {@link ChatMediaErrorCode#PHOTO_STORAGE_UNAVAILABLE} 로 변환한다.</p>
     *
     * @param objectKey S3 객체 키
     * @return InputStream + contentType + etag
     * @throws BusinessException {@link NoSuchKeyException} → PHOTO_NOT_FOUND, 그 외 SDK 실패 → PHOTO_STORAGE_UNAVAILABLE
     * @since 2026-05-18
     */
    @Override
    public BinaryStream getBinary(final String objectKey) {
        final GetObjectRequest request = GetObjectRequest.builder()
                .bucket(this.props.bucket())
                .key(objectKey)
                .build();

        try {
            final ResponseInputStream<GetObjectResponse> stream = this.s3Client.getObject(request);
            final GetObjectResponse meta = stream.response();
            log.debug("S3 객체 binary 스트림 조회 — objectKey={}, etag={}", objectKey, meta.eTag());
            return new BinaryStream(stream, meta.contentType(), meta.eTag());

        } catch (final NoSuchKeyException e) {
            log.warn("S3 객체 없음 — objectKey={}", objectKey);
            throw new BusinessException(ChatMediaErrorCode.PHOTO_NOT_FOUND);

        } catch (final SdkException e) {
            log.warn("S3 객체 조회 실패 — objectKey={}, message={}", objectKey, e.getMessage());
            throw new BusinessException(ChatMediaErrorCode.PHOTO_STORAGE_UNAVAILABLE);
        }
    }
}
