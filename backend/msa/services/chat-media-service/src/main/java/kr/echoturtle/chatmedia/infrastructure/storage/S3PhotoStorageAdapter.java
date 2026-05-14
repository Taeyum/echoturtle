package kr.echoturtle.chatmedia.infrastructure.storage;

import kr.echoturtle.chatmedia.application.port.PhotoStoragePort;
import kr.echoturtle.chatmedia.config.ChatMediaS3Properties;
import kr.echoturtle.chatmedia.error.ChatMediaErrorCode;
import kr.echoturtle.common.web.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PresignedPutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

import java.time.Duration;
import java.time.Instant;

/**
 * AWS SDK v2 S3Presigner 기반 {@link PhotoStoragePort} 구현 어댑터.
 *
 * <p>MinIO(local) 와 AWS S3(prod) 모두 presigned PUT URL 을 발급한다.
 * SDK 예외 발생 시 {@link ChatMediaErrorCode#PHOTO_STORAGE_UNAVAILABLE} 로 변환한다.</p>
 *
 * @since 2026-05-14
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class S3PhotoStorageAdapter implements PhotoStoragePort {

    private final S3Presigner s3Presigner;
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
}
