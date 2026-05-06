package kr.echoturtle.monolithicapp.auth.application.dto;

import java.util.UUID;

/**
 * 테스트용 Access JWT 발급 명령.
 *
 * @param userId       JWT subject로 사용할 사용자 ID
 * @param role         사용자 role
 * @param accountState 계정 상태
 * @param guestId      게스트 연결 ID
 * @since 2026-05-04
 */
public record TestAuthTokenCommand(
        UUID userId,
        String role,
        String accountState,
        UUID guestId
) {}
