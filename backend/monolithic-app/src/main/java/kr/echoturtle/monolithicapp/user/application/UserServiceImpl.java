package kr.echoturtle.monolithicapp.user.application;

import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.common.persistence.UuidV7Generator;
import kr.echoturtle.monolithicapp.user.application.port.RoleChangeTokenRevocationPort;
import kr.echoturtle.monolithicapp.user.domain.AccountState;
import kr.echoturtle.monolithicapp.user.domain.User;
import kr.echoturtle.monolithicapp.user.domain.UserCreationOutcome;
import kr.echoturtle.monolithicapp.user.domain.UserOAuthLink;
import kr.echoturtle.monolithicapp.user.dto.GuestProvisionCommand;
import kr.echoturtle.monolithicapp.user.dto.NicknameAvailabilityResponse;
import kr.echoturtle.monolithicapp.user.dto.ProfileUpdateRequest;
import kr.echoturtle.monolithicapp.user.dto.ProfileUpdateResponse;
import kr.echoturtle.monolithicapp.user.dto.PromoteCommand;
import kr.echoturtle.monolithicapp.user.dto.RegisterCommand;
import kr.echoturtle.monolithicapp.user.dto.UserResponse;
import kr.echoturtle.monolithicapp.user.error.UserErrorCode;
import kr.echoturtle.monolithicapp.user.infrastructure.persistence.UserOAuthLinkRepository;
import kr.echoturtle.monolithicapp.user.infrastructure.persistence.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.Collection;
import java.util.Collections;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * {@link UserService} 구현체.
 *
 * <p>설계 근거: API spec 200_user-service-design-v3, transaction-management.md.</p>
 *
 * <p>트랜잭션 경계 설계:</p>
 * <ul>
 *   <li>클래스 레벨 {@code @Transactional(readOnly = true)} — 조회 메서드 기본값.</li>
 *   <li>쓰기 메서드는 {@code @Transactional}을 별도 선언하여 readOnly를 오버라이드한다.</li>
 *   <li>외부 HTTP 호출은 본 클래스에 없다 — {@code OAuthLoginUseCase}에서 분리됨.</li>
 * </ul>
 *
 * @since 2026-04-23
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UserServiceImpl implements UserService {

    private static final Pattern NICKNAME_PATTERN = Pattern.compile("^[가-힣a-zA-Z0-9]{2,10}$");

    private final UserRepository userRepo;
    private final UserOAuthLinkRepository linkRepo;
    private final UuidV7Generator uuidGen;
    private final RoleChangeTokenRevocationPort revocationPort;

    /**
     * OAuth 흐름에서 사용자를 조회/생성/승격한다.
     *
     * <p>게스트 세션이 존재하면 {@link #promoteToRegistered}를 통해 게스트를 등록 회원으로 승격하고
     * {@link UserCreationOutcome.PromotedFromGuest}를 반환한다.
     * 게스트 세션이 없으면 기존 OAuth 연결을 확인하여, 존재하면 {@link UserCreationOutcome.LoggedInExisting},
     * 없으면 신규 생성 후 {@link UserCreationOutcome.NewlyCreated}를 반환한다.</p>
     *
     * @param email       OAuth provider로부터 받은 이메일
     * @param nickname    OAuth provider로부터 받은 닉네임 (nullable)
     * @param provider    OAuth provider 식별자
     * @param externalId  OAuth provider의 사용자 고유 ID
     * @param guestUserId 현재 세션의 게스트 사용자 ID (게스트 세션 없으면 null)
     * @return 처리 결과를 나타내는 {@link UserCreationOutcome}
     * @throws BusinessException 이메일 중복 (USER_002), 사용자 미존재 (USER_001)
     * @since 2026-04-25
     */
    @Override
    @Transactional
    public UserCreationOutcome findOrCreateOrPromote(final String email, final String nickname,
                                                     final String provider, final String externalId,
                                                     final UUID guestUserId) {
        if (guestUserId != null) {
            final UserResponse promoted = promoteToRegistered(guestUserId,
                    new PromoteCommand(email, externalId, provider, nickname));
            return new UserCreationOutcome.PromotedFromGuest(promoted);
        }

        // 기존 OAuth 연결 확인 — 존재하면 재로그인
        final Optional<UserOAuthLink> existingLink =
                this.linkRepo.findByProviderAndExternalId(provider, externalId);
        if (existingLink.isPresent()) {
            final User existingUser = this.userRepo.findById(existingLink.get().getUserId())
                    .orElseThrow(() -> new BusinessException(UserErrorCode.USER_NOT_FOUND));
            return new UserCreationOutcome.LoggedInExisting(toResponse(existingUser));
        }

        // 신규 생성 — createRegistered 위임 (내부에서 OAuth 링크 저장 포함)
        final UserResponse created = createRegistered(new RegisterCommand(email, externalId, provider, nickname));
        return new UserCreationOutcome.NewlyCreated(created);
    }

    /**
     * 게스트 사용자를 생성한다.
     *
     * <p>guestIdHint가 null이면 새 UUIDv7을 발급한다.
     * 동일한 guestId가 이미 존재하면 {@code USER_002} 예외를 던진다.</p>
     *
     * @param command 게스트 생성 커맨드
     * @return 생성된 게스트 사용자 응답
     * @throws BusinessException guestId 중복 시 (USER_002)
     * @since 2026-04-23
     */
    @Override
    @Transactional
    public UserResponse createGuest(final GuestProvisionCommand command) {
        final UUID id = this.uuidGen.next();
        final UUID guestId = (command.guestIdHint() == null)
                ? this.uuidGen.next()
                : command.guestIdHint();

        if (this.userRepo.findByGuestId(guestId).isPresent()) {
            throw new BusinessException(UserErrorCode.ALREADY_EXISTS, "이미 존재하는 guestId: " + guestId);
        }

        final User saved = this.userRepo.save(User.newGuest(id, guestId));
        return toResponse(saved);
    }

    /**
     * guestId로 사용자를 조회한다.
     *
     * @param guestId 게스트 세션 식별자
     * @return 해당 guestId의 사용자 응답 (없으면 empty)
     * @since 2026-04-23
     */
    @Override
    public Optional<UserResponse> findByGuestId(final UUID guestId) {
        return this.userRepo.findByGuestId(guestId).map(UserServiceImpl::toResponse);
    }

    /**
     * 사용자 ID로 사용자를 조회한다.
     *
     * <p>미존재 시 USER_001, 익명화된 경우 USER_005를 던진다.</p>
     *
     * @param userId 사용자 ID
     * @return 사용자 응답
     * @throws BusinessException 사용자 미존재 (USER_001) 또는 익명화됨 (USER_005)
     * @since 2026-04-23
     */
    @Override
    public UserResponse findById(final UUID userId) {
        final User user = this.userRepo.findById(userId)
                .orElseThrow(() -> new BusinessException(UserErrorCode.USER_NOT_FOUND));
        if (user.getAnonymizedAt() != null) {
            throw new BusinessException(UserErrorCode.ANONYMIZED);
        }
        return toResponse(user);
    }

    /**
     * 사용자 ID 목록으로 사용자를 배치 조회한다.
     *
     * @param userIds 사용자 ID 목록
     * @return 사용자 ID별 응답 Map
     * @since 2026-04-25
     */
    @Override
    public Map<UUID, UserResponse> findByIdIn(final Collection<UUID> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Collections.emptyMap();
        }
        final Map<UUID, UserResponse> usersById = this.userRepo.findAllById(userIds)
                .stream()
                .filter(user -> user.getAnonymizedAt() == null)
                .map(UserServiceImpl::toResponse)
                .collect(Collectors.toMap(UserResponse::id, Function.identity()));
        if (usersById.size() != userIds.stream().distinct().count()) {
            throw new BusinessException(UserErrorCode.USER_NOT_FOUND);
        }
        return usersById;
    }

    /**
     * 게스트 사용자를 등록 회원으로 전환한다.
     *
     * <p>UserOAuthLink 레코드를 생성하여 OAuth provider 연결 정보를 저장한다.</p>
     *
     * @param guestUserId 전환 대상 게스트 사용자 ID
     * @param command     전환 커맨드
     * @return 전환 완료된 사용자 응답
     * @throws BusinessException 사용자 미존재 (USER_001), 이미 등록됨 (USER_003), 이메일 중복 (USER_002)
     * @since 2026-04-23
     */
    @Override
    @Transactional
    public UserResponse promoteToRegistered(final UUID guestUserId, final PromoteCommand command) {
        final User user = this.userRepo.findByIdForUpdate(guestUserId)
                .orElseThrow(() -> new BusinessException(UserErrorCode.USER_NOT_FOUND));

        if (user.getAccountState() == AccountState.REGISTERED) {
            throw new BusinessException(UserErrorCode.ALREADY_REGISTERED);
        }

        if (command.email() != null && this.userRepo.existsByEmail(command.email())) {
            throw new BusinessException(UserErrorCode.ALREADY_EXISTS, "이미 사용 중인 이메일: " + command.email());
        }

        user.promote(command.email(), command.nickname());

        this.linkRepo.save(UserOAuthLink.of(
                this.uuidGen.next(),
                guestUserId,
                command.provider(),
                command.externalId(),
                command.email()
        ));

        return toResponse(user);
    }

    /**
     * 게스트 쿠키 흡수 감사 시각을 기록한다.
     *
     * @param userId    사용자 ID
     * @param claimedAt 흡수 처리 시각
     * @since 2026-04-25
     */
    @Override
    @Transactional
    public void markClaimed(final UUID userId, final Instant claimedAt) {
        final User user = this.userRepo.findById(userId)
                .orElseThrow(() -> new BusinessException(UserErrorCode.USER_NOT_FOUND));
        user.markClaimed(claimedAt);
    }

    /**
     * 신규 등록 회원을 생성한다.
     *
     * <p>기존에 동일한 (provider, externalId) OAuth 연결이 존재하면 기존 사용자를 반환하여
     * 중복 생성을 방지한다 (Issue #13 리뷰어 Mi-3 우려 해소).</p>
     *
     * @param command 등록 커맨드
     * @return 생성되거나 기존에 존재하는 사용자 응답
     * @throws BusinessException 이메일 중복 시 (USER_002)
     * @since 2026-04-23
     */
    @Override
    @Transactional
    public UserResponse createRegistered(final RegisterCommand command) {
        // Mi-3 해소: 기존 OAuth 연결이 있으면 기존 사용자 반환 (재로그인 幂等)
        final Optional<UserOAuthLink> existingLink =
                this.linkRepo.findByProviderAndExternalId(command.provider(), command.externalId());
        if (existingLink.isPresent()) {
            final User existingUser = this.userRepo.findById(existingLink.get().getUserId())
                    .orElseThrow(() -> new BusinessException(UserErrorCode.USER_NOT_FOUND));
            return toResponse(existingUser);
        }

        if (command.email() != null && this.userRepo.existsByEmail(command.email())) {
            throw new BusinessException(UserErrorCode.ALREADY_EXISTS, "이미 사용 중인 이메일: " + command.email());
        }

        final UUID id = this.uuidGen.next();
        final User saved = this.userRepo.save(
                User.newRegistered(id, command.email(), command.nickname()));

        this.linkRepo.save(UserOAuthLink.of(
                this.uuidGen.next(),
                id,
                command.provider(),
                command.externalId(),
                command.email()
        ));

        return toResponse(saved);
    }

    /**
     * 사용자의 마지막 활동 시각을 현재 시각으로 갱신한다.
     *
     * <p>비동기 처리로 요청 응답 지연을 방지한다.
     * {@code MonolithicAppApplication}의 {@code @EnableAsync}가 활성화되어 있어야 한다.</p>
     *
     * @param userId 사용자 ID
     * @since 2026-04-23
     */
    @Override
    @Async
    @Transactional
    public void touchLastActiveAt(final UUID userId) {
        this.userRepo.findById(userId).ifPresent(User::touch);
    }

    /**
     * 현재 로그인한 사용자의 프로필을 조회한다.
     *
     * @param userId 사용자 ID
     * @return 사용자 응답
     * @throws BusinessException 사용자 미존재 (USER_001) 또는 익명화됨 (USER_005)
     * @since 2026-04-23
     */
    @Override
    public UserResponse getMe(final UUID userId) {
        return findById(userId);
    }

    @Override
    public NicknameAvailabilityResponse checkNickname(final UUID userId, final String nickname) {
        final String normalizedNickname = normalizeNickname(nickname);
        validateNicknameFormat(normalizedNickname);
        return new NicknameAvailabilityResponse(!isNicknameDuplicated(userId, normalizedNickname));
    }

    /**
     * 현재 로그인한 사용자의 프로필(표시 이름)을 수정한다.
     *
     * @param userId 사용자 ID
     * @param req    수정 요청 (nickname)
     * @return 수정된 프로필 응답
     * @throws BusinessException 사용자 미존재 시 (USER_001)
     * @since 2026-04-23
     */
    @Override
    @Transactional
    public ProfileUpdateResponse updateMyProfile(final UUID userId, final ProfileUpdateRequest req) {
        final User user = this.userRepo.findById(userId)
                .orElseThrow(() -> new BusinessException(UserErrorCode.USER_NOT_FOUND));
        if (req.nickname() != null) {
            final String normalizedNickname = normalizeNickname(req.nickname());
            validateNicknameFormat(normalizedNickname);
            if (!normalizedNickname.equals(user.getNickname())
                    && isNicknameDuplicated(userId, normalizedNickname)) {
                throw new BusinessException(UserErrorCode.NICKNAME_DUPLICATED);
            }
            user.updateNickname(normalizedNickname);
        }
        user.updateProfileImageUrl(req.profileImageUrl());
        return new ProfileUpdateResponse(user.getId(), user.getNickname(), user.getProfileImageUrl(), user.getUpdatedAt());
    }

    private static String normalizeNickname(final String nickname) {
        return nickname == null ? "" : nickname.trim();
    }

    private static void validateNicknameFormat(final String nickname) {
        if (!NICKNAME_PATTERN.matcher(nickname).matches()) {
            throw new BusinessException(UserErrorCode.NICKNAME_INVALID_FORMAT);
        }
    }

    private boolean isNicknameDuplicated(final UUID userId, final String nickname) {
        return this.userRepo.existsActiveByNicknameExcludingUserId(nickname, userId);
    }

    /**
     * 현재 로그인한 사용자를 탈퇴(소프트 삭제)한다.
     *
     * <p>PII를 익명화하고 {@code anonymizedAt}을 설정한다.
     * 트랜잭션 commit 이후 해당 사용자의 Refresh Token 전체를 폐기하여
     * 탈퇴 직전 발급된 access token TTL 잔여 시간 동안의 API 호출을 방지한다.
     * 트랜잭션이 롤백되면 Refresh Token 폐기는 실행되지 않는다.</p>
     *
     * @param userId 사용자 ID
     * @throws BusinessException 사용자 미존재 시 (USER_001)
     * @since 2026-04-23
     */
    @Override
    @Transactional
    public void deactivateMe(final UUID userId) {
        final User user = this.userRepo.findById(userId)
                .orElseThrow(() -> new BusinessException(UserErrorCode.USER_NOT_FOUND));
        user.anonymize();
        this.revocationPort.revokeAllForUserAfterCommit(userId);
    }

    /**
     * {@link User} 엔티티를 {@link UserResponse} DTO로 변환한다.
     *
     * @param user 변환 대상 엔티티
     * @return 변환된 응답 DTO
     */
    private static UserResponse toResponse(final User user) {
        return new UserResponse(
                user.getId(),
                user.getAccountState().name(),
                user.getRole() == null ? null : user.getRole().name(),
                user.getGuestId(),
                user.getEmail(),
                user.getNickname(),
                user.getProfileImageUrl(),
                user.getPromotedAt(),
                user.getAnonymizedAt(),
                user.getLastActiveAt(),
                user.getCreatedAt()
        );
    }
}
