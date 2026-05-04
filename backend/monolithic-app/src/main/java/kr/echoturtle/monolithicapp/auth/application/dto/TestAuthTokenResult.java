package kr.echoturtle.monolithicapp.auth.application.dto;

/**
 * 테스트용 Access JWT 발급 결과.
 *
 * @param accessToken 발급된 Access JWT
 * @param expiresIn   Access Token 유효 시간(초)
 * @since 2026-05-04
 */
public record TestAuthTokenResult(
        String accessToken,
        long expiresIn
) {}
