package kr.echoturtle.monolithicapp.auth.api.dto;

/**
 * Access Token 갱신 응답 DTO.
 *
 * <p>Refresh Token 은 Cookie 단독 채널로 전달되므로 응답 body 에 포함하지 않는다.
 * Access Token 은 ADR-1 출구 형상에 따라 body 유지 — 메모리 + Bearer 헤더의 유일한 전달 경로이다.
 * {@code reuseDetected} 와 {@code invalidateGuestSession} 은 Story 3.1 에서 HTTP status + code 기반
 * 분기로 전환되었으므로 body 필드에서 제거한다.</p>
 *
 * @param accessToken 새로 발급된 Access JWT (body 유지 — Access Token 의 유일한 전달 채널)
 * @param tokenType   토큰 타입 (항상 "Bearer")
 * @param expiresIn   Access Token 유효 시간(초)
 * @since 2026-04-23
 */
public record TokenRefreshResponse(
        String accessToken,
        String tokenType,
        long expiresIn
) {}
