package kr.echoturtle.monolithicapp.auth.api.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * Access Token 갱신 요청 DTO.
 *
 * @param refreshToken 갱신에 사용할 Refresh JWT 문자열
 * @since 2026-04-23
 */
public record TokenRefreshRequest(@NotBlank String refreshToken) {}
