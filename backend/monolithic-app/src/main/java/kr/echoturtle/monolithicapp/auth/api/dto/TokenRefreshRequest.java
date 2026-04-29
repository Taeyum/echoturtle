package kr.echoturtle.monolithicapp.auth.api.dto;

/**
 * Access Token 갱신 요청 DTO.
 *
 * <p>Cookie 단독 호출 시 본문 부재를 허용하기 위해 {@code refreshToken} 은 null 을 허용한다.
 * 토큰 존재 여부 검증은 {@code RefreshTokenCookieResolver} 에서 수행한다.</p>
 *
 * @param refreshToken 갱신에 사용할 Refresh JWT 문자열 (null 허용 — Cookie fallback 지원)
 * @since 2026-04-23
 */
public record TokenRefreshRequest(String refreshToken) {}
