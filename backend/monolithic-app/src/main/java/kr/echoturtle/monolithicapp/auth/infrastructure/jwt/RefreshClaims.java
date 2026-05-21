package kr.echoturtle.monolithicapp.auth.infrastructure.jwt;

import java.time.Instant;
import java.util.UUID;

/**
 * Refresh Token 검증 후 추출된 클레임 정보를 담는 record.
 *
 * <p>필드 설명:</p>
 * <ul>
 *   <li>{@code sub} — 사용자 ID (UUID)</li>
 *   <li>{@code jti} — JWT ID (UUID)</li>
 *   <li>{@code fid} — Refresh Token family ID (UUID)</li>
 *   <li>{@code iat} — 발급 시각</li>
 *   <li>{@code exp} — 만료 시각</li>
 * </ul>
 *
 * @param sub 사용자 ID
 * @param jti JWT ID
 * @param fid family ID
 * @param iat 발급 시각
 * @param exp 만료 시각
 * @since 2026-04-23
 */
public record RefreshClaims(
        UUID sub,
        UUID jti,
        UUID fid,
        Instant iat,
        Instant exp
) {}
