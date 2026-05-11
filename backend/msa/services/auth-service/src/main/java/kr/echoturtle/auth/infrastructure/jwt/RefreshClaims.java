package kr.echoturtle.auth.infrastructure.jwt;

import java.time.Instant;
import java.util.UUID;

/**
 * 검증된 Refresh Token 의 클레임 정보를 담는 record.
 *
 * @param sub 사용자 ID (subject 클레임)
 * @param jti JWT ID
 * @param fid Refresh Token family ID
 * @param iat 발급 시각
 * @param exp 만료 시각
 * @since 2026-05-10
 */
public record RefreshClaims(
        UUID sub,
        UUID jti,
        UUID fid,
        Instant iat,
        Instant exp
) {}
