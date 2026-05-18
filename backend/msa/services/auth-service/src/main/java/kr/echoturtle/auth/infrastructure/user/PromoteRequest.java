package kr.echoturtle.auth.infrastructure.user;

import java.util.UUID;

/**
 * user-service {@code POST /internal/users/promote} 요청 body.
 *
 * <p>{@code email} 은 신규 REGISTERED 분기 DB CHECK 제약(email IS NOT NULL) 충족을 위해
 * provider 가 제공한 이메일을 전달한다. provider 가 이메일 동의를 제공하지 않으면
 * user-service 가 {@code EMAIL_REQUIRED} BusinessException 으로 거절한다.</p>
 *
 * @param guestId    게스트 세션 ID (null 허용)
 * @param provider   OAuth provider 식별자
 * @param externalId provider 측 사용자 ID
 * @param email      이메일 주소 (provider 미제공 시 null — user-service 에서 거절)
 * @param nickname   OAuth 표시 이름 (null 허용)
 * @since 2026-05-10
 */
public record PromoteRequest(
        UUID guestId,
        String provider,
        String externalId,
        String email,
        String nickname
) {}
