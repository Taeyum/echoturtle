package kr.echoturtle.monolithicapp.auth.infrastructure.jwt;

import java.time.Instant;
import java.util.UUID;

/**
 * Refresh Token 발급 결과를 담는 record.
 *
 * @param token     서명된 Refresh JWT 문자열
 * @param jti       JWT ID
 * @param familyId  family ID
 * @param expiresAt 만료 시각
 * @since 2026-04-23
 */
public record IssuedRefresh(String token, UUID jti, UUID familyId, Instant expiresAt) {}
