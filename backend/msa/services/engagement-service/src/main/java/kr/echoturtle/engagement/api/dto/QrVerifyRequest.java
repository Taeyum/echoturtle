package kr.echoturtle.engagement.api.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * 외부 path QR 인증 요청 DTO.
 *
 * <p>{@code PATCH /api/v1/participations/{participationId}/verify} 의 요청 body 로 사용된다.
 * 클라이언트는 raw QR 토큰(43자 Base64URL)을 그대로 전달한다.
 * Service layer 에서 SHA-256 변환 후 DB 저장 hash 와 비교한다.</p>
 *
 * @param qrToken raw QR 토큰 (필수, 공백 불가)
 * @since 2026-05-17
 */
public record QrVerifyRequest(
        @NotBlank String qrToken
) {}
