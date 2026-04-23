package kr.echoturtle.monolithicapp.engagement.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.OffsetDateTime;

/**
 * QR 코드 인증 요청 DTO.
 *
 * @param qrToken    스캔된 QR 토큰 문자열 (필수)
 * @param verifiedAt QR 인증 완료 일시 (필수)
 * @since 2026-04-23
 */
public record QrVerifyRequest(
        @NotBlank String qrToken,
        @NotNull OffsetDateTime verifiedAt
) {
}
