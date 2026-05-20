package kr.echoturtle.auth.infrastructure.user;

import java.util.UUID;

/**
 * user-service 내부 API 클라이언트 포트.
 *
 * <p>auth-service 는 이 포트를 통해 게스트 promote/신규 사용자 생성을 동기 호출하고,
 * JWT 갱신 시 사용자 스냅샷을 조회하며, 게스트 자격 흡수(claim)를 요청한다.</p>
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
     *       body {@code { guestId?, provider, externalId, email?, nickname? }}</li>
     *   <li>Response: {@code 200 { userId, role, accountState, wasNewlyCreated }}</li>
     *   <li>Idempotency: {@code (provider, externalId)} 또는 {@code guestId} 로 멱등 처리</li>
     *   <li>{@code email} 누락 시 user-service 가 신규 REGISTERED row 생성 단계에서
     *       {@code EMAIL_REQUIRED} BusinessException 으로 거절한다 (DB CHECK 제약 사전 차단).</li>
     * </ul>
     *
     * @param guestId    게스트 세션 ID (게스트 없으면 null)
     * @param provider   OAuth provider 식별자
     * @param externalId provider 측 사용자 ID
     * @param email      OAuth provider 가 제공한 이메일 (provider 미제공 시 null)
     * @param nickname   OAuth provider 로부터 조회한 표시 이름 (null 허용)
     * @return user_core.users row 에서 조회한 사용자 컨텍스트 (wasNewlyCreated 포함)
     */
    UserContext promoteOrCreate(UUID guestId, String provider, String externalId, String email, String nickname);

    /**
     * JWT 갱신 시 사용자 역할/계정 상태의 신뢰 출처(SoT)를 조회한다.
     *
     * <p>contract 가정:</p>
     * <ul>
     *   <li>Request: {@code GET /internal/users/{userId}/snapshot}</li>
     *   <li>Response: {@code 200 { userId, role, accountState, anonymizedAt }}</li>
     *   <li>사용자를 찾을 수 없거나 익명화된 경우 404를 반환한다 (fail-closed).</li>
     * </ul>
     *
     * @param userId 조회할 사용자 ID
     * @return 사용자 스냅샷 컨텍스트
     * @throws kr.echoturtle.auth.application.UserServiceUnavailableException user-service 가 5xx 응답이거나 응답 body 가 null 인 경우
     */
    UserSnapshotContext getSnapshot(UUID userId);

    /**
     * 게스트 자격을 등록 사용자에 흡수하도록 user-service에 요청한다.
     *
     * <p>contract 가정:</p>
     * <ul>
     *   <li>Request: {@code POST /internal/users/{userId}/claim-guest}
     *       body {@code { guestId }}</li>
     *   <li>Response: {@code 200 { userId, claimedGuestId, invalidateGuestSession }}</li>
     *   <li>Idempotency: 동일 (userId, guestId) 쌍은 멱등하게 처리된다.</li>
     * </ul>
     *
     * @param userId  자격을 흡수할 등록 사용자 ID
     * @param guestId 흡수 대상 게스트 사용자 ID
     * @return claim 처리 결과 컨텍스트
     * @throws kr.echoturtle.auth.application.UserServiceUnavailableException user-service 가 5xx 응답이거나 응답 body 가 null 인 경우
     */
    ClaimResultContext claimGuest(UUID userId, UUID guestId);
}
