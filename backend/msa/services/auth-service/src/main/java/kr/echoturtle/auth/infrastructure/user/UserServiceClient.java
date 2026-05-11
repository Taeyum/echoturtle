package kr.echoturtle.auth.infrastructure.user;

import java.util.UUID;

/**
 * user-service 내부 API 클라이언트 포트.
 *
 * <p>auth-service 는 이 포트를 통해 게스트 promote/신규 사용자 생성을 동기 호출한다.
 * user-service {@code POST /internal/users/promote} 와 계약을 공유한다.</p>
 *
 * <p>Idempotency 는 user-service 의 {@code (provider, externalId)} 또는 {@code guestId} 기반
 * 멱등 처리에 의존하며 auth-service 는 중복 호출에 대해 별도 재시도 로직을 두지 않는다.</p>
 *
 * @since 2026-05-10
 */
public interface UserServiceClient {

    /**
     * 게스트를 정식 사용자로 승격하거나 신규 사용자를 생성한다.
     *
     * <p>contract 가정:</p>
     * <ul>
     *   <li>Request: {@code POST /internal/users/promote}
     *       body {@code { guestId?, provider, externalId, nickname }}</li>
     *   <li>Response: {@code 200 { userId, role, accountState }}</li>
     *   <li>Idempotency: {@code (provider, externalId)} 또는 {@code guestId} 로 멱등 처리</li>
     * </ul>
     *
     * @param guestId    게스트 세션 ID (게스트 없으면 null)
     * @param provider   OAuth provider 식별자
     * @param externalId provider 측 사용자 ID
     * @param nickname   OAuth provider 로부터 조회한 표시 이름 (null 허용)
     * @return user_core.users row 에서 조회한 사용자 컨텍스트
     */
    UserContext promoteOrCreate(UUID guestId, String provider, String externalId, String nickname);
}
