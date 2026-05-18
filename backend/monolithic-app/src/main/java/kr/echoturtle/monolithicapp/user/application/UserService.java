package kr.echoturtle.monolithicapp.user.application;

import kr.echoturtle.monolithicapp.user.domain.UserCreationOutcome;
import kr.echoturtle.monolithicapp.user.dto.GuestProvisionCommand;
import kr.echoturtle.monolithicapp.user.dto.NicknameAvailabilityResponse;
import kr.echoturtle.monolithicapp.user.dto.ProfileUpdateRequest;
import kr.echoturtle.monolithicapp.user.dto.ProfileUpdateResponse;
import kr.echoturtle.monolithicapp.user.dto.PromoteCommand;
import kr.echoturtle.monolithicapp.user.dto.RegisterCommand;
import kr.echoturtle.monolithicapp.user.dto.UserResponse;

import java.util.Optional;
import java.util.Map;
import java.util.Collection;
import java.time.Instant;
import java.util.UUID;

/**
 * User 도메인 서비스 인터페이스 — 내부(internal) 6개 + 공개(public) 3개 메서드.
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
 *   <li>{@link #getMe}</li>
 *   <li>{@link #updateMyProfile}</li>
 *   <li>{@link #deactivateMe}</li>
 * </ul>
 *
 * <p>설계 근거: API spec 200_user-service-design-v3 §4</p>
 *
 * @since 2026-04-23
 */
public interface UserService {

    /**
     * OAuth 흐름에서 사용자를 조회/생성/승격한다.
     *
     * <p>게스트 세션이 존재하면 해당 게스트를 등록 회원으로 승격하고, 없으면 신규 등록 회원을 생성한다.
     * 기존에 동일한 (provider, externalId) OAuth 연결이 있으면 기존 사용자를 반환한다 (재로그인 멱등).
     * 반환된 {@link UserCreationOutcome}의 variant를 switch pattern matching 으로 처리하여
     * {@code isNewUser} 여부를 exhaustive 하게 결정한다.</p>
     *
     * @param email         OAuth provider로부터 받은 이메일
     * @param nickname      OAuth provider로부터 받은 닉네임 (nullable)
     * @param provider      OAuth provider 식별자
     * @param externalId    OAuth provider의 사용자 고유 ID
     * @param guestUserId   현재 세션의 게스트 사용자 ID (게스트 세션 없으면 null)
     * @return 처리 결과를 나타내는 {@link UserCreationOutcome} (NewlyCreated / PromotedFromGuest / LoggedInExisting)
     * @throws kr.echoturtle.monolithicapp.common.error.BusinessException 이메일 중복 (USER_002), 사용자 미존재 (USER_001)
     * @since 2026-04-25
     */
    UserCreationOutcome findOrCreateOrPromote(String email, String nickname, String provider,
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
     * 사용자 ID 목록으로 사용자를 배치 조회한다.
     *
     * @param userIds 사용자 ID 목록
     * @return 사용자 ID별 응답 Map
     * @throws kr.echoturtle.monolithicapp.common.error.BusinessException 조회되지 않는 사용자가 있으면 USER_001
     * @since 2026-04-25
     */
    Map<UUID, UserResponse> findByIdIn(Collection<UUID> userIds);

    /**
     * 게스트 사용자를 등록 회원으로 전환한다.
     *
     * <p>게스트 계정의 데이터를 유지하면서 OAuth 정보를 연결한다.
     * 이미 REGISTERED 상태이면 {@code BusinessException(USER_003)},
     * 이메일 중복이면 {@code BusinessException(USER_002)}를 던진다.</p>
     *
     * @param guestUserId 전환 대상 게스트 사용자 ID
     * @param command     전환 커맨드 (이메일, externalId, provider, nickname)
     * @return 전환 완료된 사용자 응답
     * @throws kr.echoturtle.monolithicapp.common.error.BusinessException 사용자 미존재 (USER_001), 이미 등록됨 (USER_003), 이메일 중복 (USER_002)
     * @since 2026-04-23
     */
    UserResponse promoteToRegistered(UUID guestUserId, PromoteCommand command);

    /**
     * 게스트 쿠키 흡수 감사 시각을 기록한다.
     *
     * @param userId    사용자 ID
     * @param claimedAt 흡수 처리 시각
     * @since 2026-04-25
     */
    void markClaimed(UUID userId, Instant claimedAt);

    /**
     * 신규 등록 회원을 생성한다.
     *
     * <p>기존에 동일한 (provider, externalId) 연결이 존재하면 기존 사용자를 반환하여 중복 생성을 방지한다.
     * 이메일 중복이면 {@code BusinessException(USER_002)}를 던진다.</p>
     *
     * @param command 등록 커맨드 (이메일, externalId, provider, nickname)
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

    NicknameAvailabilityResponse checkNickname(UUID userId, String nickname);

    /**
     * 현재 로그인한 사용자의 프로필을 수정한다.
     *
     * @param userId 사용자 ID
     * @param req    수정 요청 (nickname)
     * @return 수정된 프로필 응답
     * @throws kr.echoturtle.monolithicapp.common.error.BusinessException 사용자 미존재 시 (USER_001)
     * @since 2026-04-23
     */
    ProfileUpdateResponse updateMyProfile(UUID userId, ProfileUpdateRequest req);

    /**
     * 현재 로그인한 사용자를 탈퇴(소프트 삭제)한다.
     *
     * <p>PII를 익명화하고 {@code anonymizedAt}을 설정한다. DB의 {@code users_state_role_consistency}
     * 제약에 따라 익명화 후 email/nickname/guestId가 모두 NULL이 된다.</p>
     *
     * @param userId 사용자 ID
     * @throws kr.echoturtle.monolithicapp.common.error.BusinessException 사용자 미존재 시 (USER_001)
     * @since 2026-04-23
     */
    void deactivateMe(UUID userId);
}
