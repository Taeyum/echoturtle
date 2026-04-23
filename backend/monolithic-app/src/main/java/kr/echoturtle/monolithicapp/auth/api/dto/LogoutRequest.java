package kr.echoturtle.monolithicapp.auth.api.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * 로그아웃 요청 DTO.
 *
 * @param refreshToken 무효화할 Refresh JWT 문자열
 * @since 2026-04-23
 */
public record LogoutRequest(@NotBlank String refreshToken) {}
