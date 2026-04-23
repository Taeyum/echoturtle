package kr.echoturtle.monolithicapp.auth.api.dto;

/**
 * Access Token 갱신 응답 DTO.
 *
 * @param accessToken           새로 발급된 Access JWT
 * @param refreshToken          Rotation된 새 Refresh JWT
 * @param tokenType             토큰 타입 (항상 "Bearer")
 * @param expiresIn             Access Token 유효 시간(초)
 * @param reuseDetected         Refresh Token 재사용 감지 여부
 * @param invalidateGuestSession 게스트 세션 쿠키를 만료시켜야 하는지 여부
 * @since 2026-04-23
 */
public record TokenRefreshResponse(
        String accessToken,
        String refreshToken,
        String tokenType,
        long expiresIn,
        boolean reuseDetected,
        boolean invalidateGuestSession
) {}
