package kr.echoturtle.chatmedia.application.port;

import java.io.InputStream;

/**
 * 사진 객체 저장소와의 계약을 정의하는 포트.
 *
 * <p>S3 호환 스토리지(MinIO, AWS S3)에 대해 presigned PUT URL 발급과 객체 binary 스트림 조회를 캡슐화한다.
 * Application 계층은 이 포트에만 의존하며 구체적인 스토리지 구현에 무관하다.</p>
 *
 * @since 2026-05-14
 */
public interface PhotoStoragePort {

    /**
     * 지정된 objectKey 에 대한 presigned PUT URL 을 발급한다.
     *
     * @param objectKey   S3 객체 키
     * @param contentType 업로드할 파일의 MIME 타입
     * @return presigned PUT URL 발급 결과
     * @since 2026-05-14
     */
    PresignResult presignPut(String objectKey, String contentType);

    /**
     * 지정된 objectKey 의 객체 binary 스트림을 조회한다.
     *
     * <p>스트림 소비자는 사용 후 반드시 {@code close()} 호출 책임을 진다 (try-with-resources 권장).
     * etag 는 S3 가 객체 저장 시 자동 생성한 값을 그대로 노출하여 client cache 검증에 사용한다.</p>
     *
     * @param objectKey S3 객체 키
     * @return binary 스트림 + contentType + etag 결과
     * @since 2026-05-18
     */
    BinaryStream getBinary(String objectKey);

    /**
     * Presigned PUT URL 발급 결과.
     *
     * <p>monolithic {@code S3PresignedUrlIssuer.PresignedUploadUrl} 와 동일한 schema 를 따른다 —
     * 응답 body 에서 클라이언트가 사용하는 {@code uploadUrl} / {@code expiresIn} 필드 이름과 일치시킨다.</p>
     *
     * @param uploadUrl 클라이언트가 PUT 업로드에 사용할 presigned URL
     * @param expiresIn URL 유효 기간 (초)
     * @since 2026-05-14
     */
    record PresignResult(String uploadUrl, long expiresIn) {
    }

    /**
     * 객체 binary 스트림 조회 결과.
     *
     * @param stream      S3 응답 InputStream (호출자가 close 책임)
     * @param contentType MIME 타입 (S3 객체 메타데이터)
     * @param etag        S3 가 발급한 ETag (큰따옴표 포함)
     * @since 2026-05-18
     */
    record BinaryStream(InputStream stream, String contentType, String etag) {
    }
}
