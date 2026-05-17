package kr.echoturtle.auth.infrastructure.user;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * user-service {@code GET /internal/users/{userId}/snapshot} 응답을 담는 컨텍스트.
 *
 * <p>JWT 갱신 시 role/accountState의 신뢰 출처(SoT)를 user-service DB에서 제공한다.
 * auth-service 는 이 값으로 Access Token claims 를 갱신한다.</p>
 *
 * @param userId       사용자 ID
 * @param role         사용자 역할 (GUEST 상태이면 null)
 * @param accountState 계정 상태 (GUEST | REGISTERED)
 * @param anonymizedAt 익명화 시각 (활성 사용자이면 null)
 * @since 2026-05-16
 */
public record UserSnapshotContext(
        UUID userId,
        String role,
        String accountState,
        OffsetDateTime anonymizedAt
) {}
