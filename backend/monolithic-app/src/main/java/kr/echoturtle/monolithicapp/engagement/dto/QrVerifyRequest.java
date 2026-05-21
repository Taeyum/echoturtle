package kr.echoturtle.monolithicapp.engagement.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * QR verification request DTO.
 *
 * @param qrToken scanned QR token
 * @since 2026-04-23
 */
public record QrVerifyRequest(
        @NotBlank String qrToken
) {
}
