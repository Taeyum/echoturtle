package kr.echoturtle.monolithicapp.crosscut.s3;

import java.time.Duration;

/**
 * S3(MinIO 포함) Presigned Upload URL 발급 포트 인터페이스.
 *
 * <p>구현체는 프로파일에 따라 교체된다.
 * prod 환경은 AWS SDK v2 기반 구현체를, 그 외 환경은 {@link S3PresignedUrlIssuerNoopStub}을 사용한다.</p>
 *
 * @since 2026-04-23
 */
public interface S3PresignedUrlIssuer {

    /**
     * 지정된 객체 키와 Content-Type에 대한 Presigned PUT URL을 발급한다.
     *
     * @param objectKey   S3 객체 키 (예: {@code raids/{raidId}/photos/{uuidv7}.jpg})
     * @param contentType 업로드할 파일의 MIME 타입 (예: {@code image/jpeg})
     * @param ttl         URL 유효 기간
     * @return Presigned URL, 객체 키, 만료 시각을 담은 응답 record
     * @since 2026-04-23
     */
    PresignedUploadUrl issueUploadUrl(String objectKey, String contentType, Duration ttl);

    /**
     * Presigned Upload URL 발급 결과.
     *
     * @param uploadUrl  클라이언트가 파일을 PUT할 Presigned URL
     * @param objectKey  서버가 생성한 S3 객체 키
     * @param expiresIn  URL 유효 기간 (초)
     * @since 2026-04-23
     */
    record PresignedUploadUrl(String uploadUrl, String objectKey, long expiresIn) {}
}
