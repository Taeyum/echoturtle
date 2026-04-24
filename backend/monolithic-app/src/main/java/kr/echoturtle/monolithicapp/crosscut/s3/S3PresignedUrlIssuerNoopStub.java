package kr.echoturtle.monolithicapp.crosscut.s3;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * S3 Presigned URL 발급 No-op 스텁.
 *
 * <p>prod 프로파일이 아닌 환경(dev, test)에서 활성화된다.
 * 실제 S3/MinIO 연동 없이 더미 URL을 반환하여 로컬 개발 및 통합 테스트를 지원한다.</p>
 *
 * @since 2026-04-23
 */
@Slf4j
@Component
@Profile("!prod")
public class S3PresignedUrlIssuerNoopStub implements S3PresignedUrlIssuer {

    private static final String NOOP_URL_TEMPLATE = "https://noop.local/upload/%s";

    /**
     * 더미 Presigned URL을 반환한다.
     *
     * <p>실제 S3 호출 없이 {@code https://noop.local/upload/{objectKey}} 형태의 URL을 생성한다.</p>
     *
     * @param objectKey   S3 객체 키
     * @param contentType 업로드할 파일의 MIME 타입
     * @param ttl         URL 유효 기간
     * @return 더미 Presigned URL 응답
     * @since 2026-04-23
     */
    @Override
    public PresignedUploadUrl issueUploadUrl(final String objectKey, final String contentType, final Duration ttl) {
        log.warn("[NOOP-STUB] S3 Presigned URL 발급 — objectKey={}, contentType={}, ttl={}", objectKey, contentType, ttl);
        final String dummyUrl = NOOP_URL_TEMPLATE.formatted(objectKey);
        return new PresignedUploadUrl(dummyUrl, objectKey, ttl.getSeconds());
    }
}
