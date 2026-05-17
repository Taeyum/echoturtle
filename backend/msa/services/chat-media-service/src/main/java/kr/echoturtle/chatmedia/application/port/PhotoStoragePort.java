package kr.echoturtle.chatmedia.application.port;

import java.time.Instant;

/**
 * 사진 객체 저장소와의 계약을 정의하는 포트.
 *
 * <p>S3 호환 스토리지(MinIO, AWS S3)에 대해 presigned PUT URL 을 발급하는 책임을 캡슐화한다.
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
     * Presigned PUT URL 발급 결과.
     *
     * @param uploadUrl  클라이언트가 PUT 업로드에 사용할 presigned URL
     * @param expiration URL 만료 시각
     * @since 2026-05-14
     */
    record PresignResult(String uploadUrl, Instant expiration) {
    }
}
