package kr.echoturtle.auth.infrastructure.jwt;

import java.time.Instant;
import java.util.UUID;

/**
 * 발급된 Refresh Token 정보를 담는 불변 record.
 *
 * @param token     직렬화된 JWT 문자열 (Set-Cookie 전용 — 응답 body 에 포함 금지)
 * @param jti       JWT ID (jti 클레임)
 * @param familyId  Refresh Token family ID
 * @param expiresAt 만료 시각
 * @since 2026-05-10
 */
public record IssuedRefresh(
        String token,
        UUID jti,
        UUID familyId,
        Instant expiresAt
) {}
