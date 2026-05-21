package kr.echoturtle.monolithicapp.common.security;

import java.util.UUID;

/**
 * JWT 인증 완료 후 SecurityContext에 주입되는 인증된 사용자 principal.
 *
 * <p>{@link UserAuthentication}의 principal 객체로 사용된다.
 * {@link AuthenticatedActor}를 구현하여 컨트롤러에서 pattern matching으로 처리된다.</p>
 *
 * @param userId       사용자 ID
 * @param role         사용자 역할 (USER/ADMIN 등)
 * @param accountState 계정 상태 (ACTIVE/PENDING 등)
 * @param guestId      이전 게스트 연결 ID (nullable)
 * @since 2026-04-23
 */
public record UserPrincipal(UUID userId, String role, String accountState, UUID guestId)
        implements AuthenticatedActor {}
