package kr.echoturtle.monolithicapp.auth.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * OAuth Authorization Code 콜백 요청 DTO.
 *
 * @param authorizationCode OAuth provider로부터 전달받은 인증 코드
 * @param redirectUri       클라이언트가 등록한 리다이렉트 URI
 * @param deviceId          클라이언트 디바이스 식별자 (optional, 최대 100자)
 * @since 2026-04-23
 */
public record OAuthLoginRequest(
        @NotBlank String authorizationCode,
        @NotBlank String redirectUri,
        @Size(max = 100) String deviceId
) {}
