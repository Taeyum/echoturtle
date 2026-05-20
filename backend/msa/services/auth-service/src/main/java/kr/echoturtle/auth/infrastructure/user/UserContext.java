package kr.echoturtle.auth.infrastructure.user;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * User Service 에서 반환하는 사용자 컨텍스트.
 *
 * <p>auth-service 가 JWT 를 발급하고, callback 응답 body 의 {@code user} 필드를 monolithic parity
 * 로 구성하기 위해 필요한 사용자 표시 필드를 모두 담는다.</p>
 *
 * @param userId           user_core.users.id — JWT sub 클레임과 동일해야 한다
 * @param role             사용자 역할 (USER / ADMIN 등, GUEST 이면 null)
 * @param accountState     계정 상태 — canonical: GUEST | REGISTERED (user-service domain 정합)
 * @param email            이메일 (nullable)
 * @param nickname         닉네임 (nullable)
 * @param profileImageUrl  프로필 이미지 URL (nullable)
 * @param guestId          게스트 세션 ID (REGISTERED 이면 null)
 * @param promotedAt       REGISTERED 전환 시각 (nullable)
 * @param anonymizedAt     익명화 시각 (nullable)
 * @param lastActiveAt     마지막 활동 시각
 * @param createdAt        계정 생성 시각
 * @param wasNewlyCreated  {@code true}이면 이번 promote 호출로 신규 사용자가 생성된 것이다
 * @since 2026-05-10
 */
public record UserContext(
        UUID userId,
        String role,
        String accountState,
        String email,
        String nickname,
        String profileImageUrl,
        UUID guestId,
        Instant promotedAt,
        Instant anonymizedAt,
        Instant lastActiveAt,
        OffsetDateTime createdAt,
        boolean wasNewlyCreated
) {}
