package kr.echoturtle.auth.infrastructure.user;

import java.util.UUID;

/**
 * User Service 에서 반환하는 사용자 컨텍스트.
 *
 * <p>auth-service 가 JWT 를 발급하기 위해 필요한 최소 필드만 담는다.</p>
 *
 * @param userId          user_core.users.id — JWT sub 클레임과 동일해야 한다
 * @param role            사용자 역할 (USER / ADMIN 등)
 * @param accountState    계정 상태 — canonical: GUEST | REGISTERED (user-service domain 정합)
 * @param wasNewlyCreated {@code true}이면 이번 promote 호출로 신규 사용자가 생성된 것이다
 * @since 2026-05-10
 */
public record UserContext(
        UUID userId,
        String role,
        String accountState,
        boolean wasNewlyCreated
) {}
