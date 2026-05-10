package kr.echoturtle.auth.infrastructure.user;

import java.util.UUID;

/**
 * user-service {@code POST /internal/users/promote} 요청 body.
 *
 * @param guestId    게스트 세션 ID (null 허용)
 * @param provider   OAuth provider 식별자
 * @param externalId provider 측 사용자 ID
 * @param nickname   OAuth 표시 이름 (null 허용)
 * @since 2026-05-10
 */
public record PromoteRequest(
        UUID guestId,
        String provider,
        String externalId,
        String nickname
) {}
