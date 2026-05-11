package kr.echoturtle.auth.application.dto;

/**
 * Access Token 갱신 응답 DTO.
 *
 * <p>Refresh Token 은 Cookie 단독 채널로 전달되므로 응답 body 에 포함하지 않는다.</p>
 *
 * @param accessToken 새로 발급된 Access JWT
 * @param tokenType   토큰 타입 (항상 "Bearer")
 * @param expiresIn   Access Token 유효 시간(초)
 * @since 2026-05-10
 */
public record TokenRefreshResponse(
        String accessToken,
        String tokenType,
        long expiresIn
) {}
