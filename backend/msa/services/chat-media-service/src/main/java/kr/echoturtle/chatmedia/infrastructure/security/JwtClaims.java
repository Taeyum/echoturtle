package kr.echoturtle.chatmedia.infrastructure.security;

import java.time.Instant;
import java.util.UUID;

/**
 * STOMP CONNECT JWT 검증 완료 후 추출된 클레임 정보.
 *
 * @param sub          사용자 ID (subject 클레임)
 * @param jti          JWT ID
 * @param iat          발급 시각
 * @param exp          만료 시각
 * @param role         사용자 역할
 * @param accountState 계정 상태
 * @param guestId      게스트 연결 ID (nullable)
 * @param kid          JWK key ID
 * @since 2026-05-19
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
