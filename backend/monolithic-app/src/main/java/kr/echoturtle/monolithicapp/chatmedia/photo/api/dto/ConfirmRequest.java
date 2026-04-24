package kr.echoturtle.monolithicapp.chatmedia.photo.api.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * 사진 업로드 확정 요청 DTO.
 *
 * <p>{@code objectKey}는 presign 단계에서 서버가 발급한 키와 정확히 일치해야 한다.
 * 불일치 시 {@code CHAT_008} 에러를 반환한다.</p>
 *
 * @param objectKey presign 응답에서 수신한 S3 객체 키
 * @since 2026-04-23
 */
public record ConfirmRequest(

        @NotBlank
        String objectKey
) {
}
