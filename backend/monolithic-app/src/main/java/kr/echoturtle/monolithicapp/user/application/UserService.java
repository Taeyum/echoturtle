package kr.echoturtle.monolithicapp.user.application;

import kr.echoturtle.monolithicapp.user.dto.GuestProvisionCommand;
import kr.echoturtle.monolithicapp.user.dto.ProfileUpdateRequest;
import kr.echoturtle.monolithicapp.user.dto.ProfileUpdateResponse;
import kr.echoturtle.monolithicapp.user.dto.PromoteCommand;
import kr.echoturtle.monolithicapp.user.dto.RegisterCommand;
import kr.echoturtle.monolithicapp.user.dto.UserResponse;

import java.util.Optional;
import java.util.UUID;

/**
 * User 도메인 서비스 인터페이스 — 내부(internal) 7개 + 공개(public) 3개 메서드.
 *
 * <p>Internal 메서드는 auth 도메인 등 다른 도메인에서 호출한다:</p>
 * <ul>
 *   <li>{@link #createGuest} — {@code GuestSessionService}</li>
 *   <li>{@link #findByGuestId} — {@code GuestSessionFilter}</li>
 *   <li>{@link #findById} — {@code TokenRefreshUseCase}</li>
 *   <li>{@link #findOrCreateOrPromote} — {@code OAuthLoginUseCase}</li>
 *   <li>{@link #promoteToRegistered} — 레거시, 직접 호출 지양</li>
 *   <li>{@link #createRegistered} — 레거시, 직접 호출 지양</li>
 *   <li>{@link #touchLastActiveAt} — {@code JwtAuthFilter}</li>
 * </ul>
 *
 * <p>Public 메서드는 {@link kr.echoturtle.monolithicapp.user.api.UserController}에서 호출한다:</p>
 * <ul>
 *   <li>{@link #getMe} — {@code GET /api/v1/users/me}</li>
 *   <li>{@link #updateMyProfile} — {@code PATCH /api/v1/users/me}</li>
 *   <li>{@link #deactivateMe} — {@code DELETE /api/v1/users/me}</li>
 * </ul>
 *
 * <p>설계 근거: API spec 200_user-service-design-v3 §4</p>
 *
 * @since 2026-04-23
 */
public interface UserService {

    /**
     * OAuth 흐름에서 사용자 조회/생성/승격 결과를 담는 DTO.
     *
     * <p>P1 Story {@code 04_oauth_sealed_outcome_refactor}에서 {@code UserCreationOutcome} sealed interface로
     * 대체될 예정이다. 현재는 boolean 기반 최소 구현으로 {@code isNewUser} 오판 버그를 복구한다.</p>
     *
     * @param user                      처리된 사용자 응답
     * @param createdOrPromotedThisCall 이번 호출에서 신규 생성 또는 승격이 발생했으면 {@code true}
     * @since 2026-04-25
     */
    record UserOAuthResult(UserResponse user, boolean createdOrPromotedThisCall) {}

    /**
     * OAuth 흐름에서 사용자를 조회/생성/승격한다.
     *
     * <p>게스트 세션이 존재하면 해당 게스트를 등록 회원으로 승격하고, 없으면 신규 등록 회원을 생성한다.
     * 기존에 동일한 (provider, externalId) OAuth 연결이 있으면 기존 사용자를 반환한다 (재로그인 멱등).
     * 이번 호출에서 실제로 생성 또는 승격이 발생한 경우에만 {@code createdOrPromotedThisCall=true}를 반환한다.</p>
     *
     * @param email         OAuth provider로부터 받은 이메일
     * @param displayName   OAuth provider로부터 받은 표시 이름 (nullable)
     * @param provider      OAuth provider 식별자
     * @param externalId    OAuth provider의 사용자 고유 ID
     * @param guestUserId   현재 세션의 게스트 사용자 ID (게스트 세션 없으면 null)
     * @return 처리된 사용자와 신규 생성/승격 여부 플래그
     * @throws kr.echoturtle.monolithicapp.common.error.BusinessException 이메일 중복 (USER_002), 사용자 미존재 (USER_001)
     * @since 2026-04-25
     */
    UserOAuthResult findOrCreateOrPromote(String email, String displayName, String provider,
                                          String externalId, UUID guestUserId);

    /**
     * 게스트 사용자를 생성한다.
     *
     * <p>guestIdHint가 null이면 서버가 UUIDv7로 발급한다.
     * 이미 동일한 guestId가 존재하면 {@code BusinessException(USER_002)}를 던진다.</p>
     *
     * @param command 게스트 생성 커맨드 (guestIdHint nullable)
     * @return 생성된 게스트 사용자 응답
     * @throws kr.echoturtle.monolithicapp.common.error.BusinessException guestId 중복 시 (USER_002)
     * @since 2026-04-23
     */
    UserResponse createGuest(GuestProvisionCommand command);

    /**
     * guestId로 사용자를 조회한다.
     *
     * @param guestId 게스트 세션 식별자
     * @return 해당 guestId의 사용자 응답 (없으면 empty)
     * @since 2026-04-23
     */
    Optional<UserResponse> findByGuestId(UUID guestId);

    /**
     * 사용자 ID로 사용자를 조회한다.
     *
     * <p>존재하지 않는 ID 조회 시 {@code BusinessException(USER_001)},
     * 익명화된 사용자 조회 시 {@code BusinessException(USER_005)}를 던진다.</p>
     *
     * @param userId 사용자 ID
     * @return 사용자 응답
     * @throws kr.echoturtle.monolithicapp.common.error.BusinessException 사용자 미존재 시 (USER_001) 또는 익명화된 경우 (USER_005)
     * @since 2026-04-23
     */
    UserResponse findById(UUID userId);

    /**
     * 게스트 사용자를 등록 회원으로 전환한다.
     *
     * <p>게스트 계정의 데이터를 유지하면서 OAuth 정보를 연결한다.
     * 이미 REGISTERED 상태이면 {@code BusinessException(USER_003)},
     * 이메일 중복이면 {@code BusinessException(USER_002)}를 던진다.</p>
     *
     * @param guestUserId 전환 대상 게스트 사용자 ID
     * @param command     전환 커맨드 (이메일, externalId, provider, displayName)
     * @return 전환 완료된 사용자 응답
     * @throws kr.echoturtle.monolithicapp.common.error.BusinessException 사용자 미존재 (USER_001), 이미 등록됨 (USER_003), 이메일 중복 (USER_002)
     * @since 2026-04-23
     */
    UserResponse promoteToRegistered(UUID guestUserId, PromoteCommand command);

    /**
     * 신규 등록 회원을 생성한다.
     *
     * <p>기존에 동일한 (provider, externalId) 연결이 존재하면 기존 사용자를 반환하여 중복 생성을 방지한다.
     * 이메일 중복이면 {@code BusinessException(USER_002)}를 던진다.</p>
     *
     * @param command 등록 커맨드 (이메일, externalId, provider, displayName)
     * @return 생성되거나 기존 존재하는 사용자 응답
     * @throws kr.echoturtle.monolithicapp.common.error.BusinessException 이메일 중복 시 (USER_002)
     * @since 2026-04-23
     */
    UserResponse createRegistered(RegisterCommand command);

    /**
     * 사용자의 마지막 활동 시각을 현재 시각으로 갱신한다 (비동기).
     *
     * <p>JwtAuthFilter에서 인증 성공 시 호출한다. 응답 지연을 방지하기 위해 비동기로 처리한다.</p>
     *
     * @param userId 사용자 ID
     * @since 2026-04-23
     */
    void touchLastActiveAt(UUID userId);

    /**
     * 현재 로그인한 사용자의 프로필을 조회한다.
     *
     * @param userId 사용자 ID
     * @return 사용자 응답
     * @throws kr.echoturtle.monolithicapp.common.error.BusinessException 사용자 미존재 (USER_001) 또는 익명화됨 (USER_005)
     * @since 2026-04-23
     */
    UserResponse getMe(UUID userId);

    /**
     * 현재 로그인한 사용자의 프로필을 수정한다.
     *
     * @param userId 사용자 ID
     * @param req    수정 요청 (displayName)
     * @return 수정된 프로필 응답
     * @throws kr.echoturtle.monolithicapp.common.error.BusinessException 사용자 미존재 시 (USER_001)
     * @since 2026-04-23
     */
    ProfileUpdateResponse updateMyProfile(UUID userId, ProfileUpdateRequest req);

    /**
     * 현재 로그인한 사용자를 탈퇴(소프트 삭제)한다.
     *
     * <p>PII를 익명화하고 {@code anonymizedAt}을 설정한다. DB의 {@code users_state_role_consistency}
     * 제약에 따라 익명화 후 email/displayName/guestId가 모두 NULL이 된다.</p>
     *
     * @param userId 사용자 ID
     * @throws kr.echoturtle.monolithicapp.common.error.BusinessException 사용자 미존재 시 (USER_001)
     * @since 2026-04-23
     */
    void deactivateMe(UUID userId);
}
