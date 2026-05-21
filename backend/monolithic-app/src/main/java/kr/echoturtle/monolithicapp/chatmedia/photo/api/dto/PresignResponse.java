package kr.echoturtle.monolithicapp.chatmedia.photo.api.dto;

import java.util.UUID;

/**
 * 사진 업로드 Presigned URL 발급 응답 DTO.
 *
 * <p>클라이언트는 {@code uploadUrl}로 PUT 요청하여 파일을 직접 업로드한 뒤,
 * {@code objectKey}를 confirm 요청에 포함시켜 서버에 업로드 완료를 알린다.</p>
 *
 * @param photoId   서버가 발급한 사진 식별자
 * @param uploadUrl S3 Presigned PUT URL
 * @param expiresIn URL 유효 기간 (초)
 * @param objectKey 서버가 생성한 S3 객체 키
 * @since 2026-04-23
 */
public record PresignResponse(
        UUID photoId,
        String uploadUrl,
        long expiresIn,
        String objectKey
) {
}
