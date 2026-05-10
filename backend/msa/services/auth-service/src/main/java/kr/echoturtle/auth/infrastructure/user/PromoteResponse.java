package kr.echoturtle.auth.infrastructure.user;

import java.util.UUID;

/**
 * user-service {@code POST /internal/users/promote} 응답 body.
 *
 * @param userId       생성/승격된 사용자 ID
 * @param role         사용자 역할
 * @param accountState 계정 상태
 * @since 2026-05-10
 */
public record PromoteResponse(
        UUID userId,
        String role,
        String accountState
) {}
