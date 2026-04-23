package kr.echoturtle.monolithicapp.auth.infrastructure.jwt;

import java.time.Instant;
import java.util.UUID;

/**
 * Access Token 검증 후 추출된 클레임 정보를 담는 record.
 *
 * <p>필드 설명:</p>
 * <ul>
 *   <li>{@code sub} — 사용자 ID (UUID)</li>
 *   <li>{@code jti} — JWT ID (UUID)</li>
 *   <li>{@code iat} — 발급 시각</li>
 *   <li>{@code exp} — 만료 시각</li>
 *   <li>{@code role} — 사용자 역할 (USER/ADMIN 등)</li>
 *   <li>{@code accountState} — 계정 상태 (ACTIVE/PENDING 등)</li>
 *   <li>{@code guestId} — 게스트 연결 ID (nullable)</li>
 *   <li>{@code kid} — 서명에 사용된 키 ID</li>
 * </ul>
 *
 * @param sub          사용자 ID
 * @param jti          JWT ID
 * @param iat          발급 시각
 * @param exp          만료 시각
 * @param role         사용자 역할
 * @param accountState 계정 상태
 * @param guestId      게스트 연결 ID (nullable)
 * @param kid          키 ID
 * @since 2026-04-23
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
