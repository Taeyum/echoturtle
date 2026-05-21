package kr.echoturtle.auth.infrastructure.jwt;

import java.time.Instant;
import java.util.UUID;

/**
 * 검증된 Access Token 의 클레임 정보를 담는 record.
 *
 * @param sub          사용자 ID (subject 클레임)
 * @param jti          JWT ID
 * @param iat          발급 시각
 * @param exp          만료 시각
 * @param role         사용자 역할
 * @param accountState 계정 상태
 * @param guestId      게스트 연결 ID (nullable)
 * @param kid          JWK key ID
 * @since 2026-05-10
 */
public record JwtClaims(
        UUID sub,
        UUID jti,
        Instant iat,
        Instant exp,
        String role,
        String accountState,
        UUID guestId,
        String kid
) {}
