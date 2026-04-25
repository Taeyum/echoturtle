package kr.echoturtle.monolithicapp.common.security;

import java.util.UUID;

/**
 * 게스트 사용자의 SecurityContext principal.
 *
 * <p>{@link GuestAuthentication}의 principal 객체로 사용된다.
 * GUEST_SESSION 쿠키 기반 인증 완료 후 SecurityContext에 주입된다.
 * {@link AuthenticatedActor}를 구현하여 컨트롤러에서 pattern matching으로 처리된다.</p>
 *
 * @param userId  게스트 사용자 ID (users 테이블의 PK)
 * @param guestId 게스트 세션 ID
 * @since 2026-04-23
 */
public record GuestPrincipal(UUID userId, UUID guestId) implements AuthenticatedActor {}
