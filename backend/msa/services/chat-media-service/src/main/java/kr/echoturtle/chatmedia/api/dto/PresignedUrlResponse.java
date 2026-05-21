package kr.echoturtle.chatmedia.api.dto;

/**
 * 사진 presign URL 발급 응답 DTO.
 *
 * <p>클라이언트는 uploadUrl 을 사용해 S3 에 직접 PUT 업로드를 수행한 후
 * objectKey 와 trashType 을 포함한 confirm 요청을 전송해야 한다.</p>
 *
 * @param photoId   서버가 발급한 사진 ID (UUIDv7 문자열) — confirm 요청의 path parameter 로 사용
 * @param uploadUrl 클라이언트가 PUT 업로드에 사용할 S3 presigned URL (유효기간 제한)
 * @param expiresIn uploadUrl 의 유효 기간 (초)
 * @param objectKey S3 객체 키 — confirm 요청 body 의 objectKey 와 동일해야 함
 * @since 2026-05-12
 */
public record PresignedUrlResponse(
        String photoId,
        String uploadUrl,
        long expiresIn,
        String objectKey
) {
}
