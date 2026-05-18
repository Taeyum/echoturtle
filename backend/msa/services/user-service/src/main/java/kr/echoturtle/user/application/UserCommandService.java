package kr.echoturtle.user.application;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import kr.echoturtle.common.domain.UuidV7Generator;
import kr.echoturtle.common.event.CloudEventEnvelope;
import kr.echoturtle.common.event.OutboxPublisher;
import kr.echoturtle.common.web.BusinessException;
import kr.echoturtle.user.domain.AccountState;
import kr.echoturtle.user.domain.OAuthProvider;
import kr.echoturtle.user.domain.User;
import kr.echoturtle.user.domain.UserOAuthLink;
import kr.echoturtle.user.infrastructure.persistence.UserOAuthLinkRepository;
import kr.echoturtle.user.infrastructure.persistence.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * User 도메인 쓰기(Command) 유스케이스를 처리한다.
 *
 * <p>Kafka 발행은 OutboxPublisher를 통해 도메인 트랜잭션 안에서 Outbox 레코드로 삽입하고,
 * PollingOutboxRelay가 비동기로 Kafka에 전달한다.
 * 트랜잭션 경계: 단일 Aggregate 수정 + Outbox INSERT = 단일 트랜잭션.</p>
 *
 * @since 2026-05-10
 */
@Slf4j
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class UserCommandService {

    private final UserRepository userRepository;
    private final UserOAuthLinkRepository oAuthLinkRepository;
    private final UuidV7Generator uuidV7Generator;
    private final OutboxPublisher outboxPublisher;
    private final Clock clock;
    private final AuthRevokePort authRevokePort;

    /**
     * 새 게스트 사용자를 생성한다.
     *
     * <p>게이트웨이가 최초 방문자를 식별하여 내부 API로 호출한다.
     * UUIDv7을 발급하고 GUEST 상태로 초기화한다.
     * guestId는 userId와 동일한 값을 사용하여 세션 식별자를 초기화한다.</p>
     *
     * @return 생성된 {@link User}
     */
    @Transactional
    public User createGuest() {
        UUID id = this.uuidV7Generator.next();
        User user = User.newGuest(id, id);
        User saved = this.userRepository.save(user);

        publishUserEvent(saved, "user.created.v1");
        log.info("게스트 사용자 생성: userId={}", saved.getId());
        return saved;
    }

    /**
     * OAuth 연결을 기준으로 기존 사용자를 반환하거나 새 REGISTERED 사용자를 생성한다.
     *
     * <p>auth-service가 소셜 로그인 완료 후 호출한다. 처리 우선순위는 다음과 같다.
     * <ol>
     *   <li>(provider, externalId) 기존 연결이 있으면 해당 사용자를 그대로 반환한다 (idempotent). wasNewlyCreated=false.</li>
     *   <li>guestId가 non-null이고 사용자가 존재하면 GUEST → REGISTERED로 승격한다. wasNewlyCreated=false.</li>
     *   <li>guestId가 null이거나 해당 게스트를 찾을 수 없으면 신규 REGISTERED 사용자를 생성한다. wasNewlyCreated=true.</li>
     * </ol>
     * </p>
     *
     * @param guestId    승격 대상 게스트 사용자 ID (null 허용 — guest cookie 없는 신규 OAuth login)
     * @param provider   OAuth 제공자
     * @param externalId 제공자 sub claim (auth-service의 externalId)
     * @param email      이메일 주소 (신규 REGISTERED 진입 시 필수, 기존 OAuth 연결 재사용 시 null 허용)
     * @param nickname   초기 닉네임 (null 허용)
     * @return 기존 또는 신규 {@link User}와 신규 생성 여부를 담은 {@link PromoteResult}
     * @throws BusinessException 기존 연결이 있으나 연결된 사용자를 찾을 수 없는 경우 ({@link UserErrorCode#USER_NOT_FOUND})
     *                            또는 신규 REGISTERED 진입 시 email 이 null/blank 인 경우 ({@link UserErrorCode#EMAIL_REQUIRED})
     */
    @Transactional
    public PromoteResult promoteOrCreate(final UUID guestId, final OAuthProvider provider,
                                 final String externalId, final String email, final String nickname) {
        Objects.requireNonNull(provider, "provider must not be null");
        Objects.requireNonNull(externalId, "externalId must not be null");

        // Step 1: (provider, externalId) 기존 연결 조회 — idempotent path
        Optional<UserOAuthLink> existingLink =
            this.oAuthLinkRepository.findByProviderAndProviderSub(provider, externalId);
        if (existingLink.isPresent()) {
            UUID existingUserId = existingLink.get().getUserId();
            User existingUser = this.userRepository.findById(existingUserId)
                .orElseThrow(() -> new BusinessException(UserErrorCode.USER_NOT_FOUND));
            log.info("기존 OAuth 연결 재사용: userId={}, provider={}", existingUserId, provider);
            return new PromoteResult(existingUser, false);
        }

        // Step 2: 신규 REGISTERED 진입 — promote 와 createNew 모두 REGISTERED CHECK 제약(email IS NOT NULL) 충족 필요
        if (email == null || email.isBlank()) {
            throw new BusinessException(UserErrorCode.EMAIL_REQUIRED);
        }

        // Step 3: guest 승격 또는 신규 생성
        final User user;
        final boolean wasNewlyCreated;
        if (guestId != null) {
            Optional<User> guestUserOpt = this.userRepository.findById(guestId);
            if (guestUserOpt.isPresent()) {
                user = guestUserOpt.get();
                user.promote(email, nickname);
                wasNewlyCreated = false;
                log.info("게스트 사용자 승격: userId={}, provider={}", guestId, provider);
            } else {
                // guestId 있으나 사용자 없음 — 신규 생성으로 대체
                user = createNewRegisteredUser(this.uuidV7Generator.next(), email, nickname);
                wasNewlyCreated = true;
                log.info("신규 사용자 생성 (orphan guestId): userId={}, provider={}", user.getId(), provider);
            }
        } else {
            // guestId == null — 신규 가입
            user = createNewRegisteredUser(this.uuidV7Generator.next(), email, nickname);
            wasNewlyCreated = true;
            log.info("신규 사용자 생성 (no guest): userId={}, provider={}", user.getId(), provider);
        }

        // Step 4: 신규 OAuth link 생성
        UUID linkId = this.uuidV7Generator.next();
        UserOAuthLink link = UserOAuthLink.create(linkId, user.getId(), provider, externalId);
        this.oAuthLinkRepository.save(link);

        publishUserEvent(user, "user.updated.v1");
        return new PromoteResult(user, wasNewlyCreated);
    }

    /**
     * 닉네임을 변경한다.
     *
     * <p>REGISTERED 상태에서만 변경 가능하다.
     * 동시 수정 충돌은 User의 @Version Optimistic Lock으로 방어한다.
     * 비관적 락(FOR UPDATE)을 사용하여 동시 닉네임 변경을 직렬화한다.</p>
     *
     * @param userId   사용자 ID
     * @param nickname 변경할 닉네임
     * @return 변경된 {@link User}
     * @throws BusinessException 사용자를 찾을 수 없는 경우
     */
    @Transactional
    public User changeNickname(final UUID userId, final String nickname) {
        Objects.requireNonNull(userId, "userId must not be null");
        if (nickname == null || nickname.isBlank()) {
            throw new BusinessException(UserErrorCode.NICKNAME_REQUIRED);
        }

        // 동시 닉네임 수정 직렬화를 위해 Pessimistic Write Lock 사용
        User user = this.userRepository.findByIdForUpdate(userId)
            .orElseThrow(() -> new BusinessException(UserErrorCode.USER_NOT_FOUND));

        user.changeNickname(nickname);
        publishUserEvent(user, "user.updated.v1");
        log.info("닉네임 변경: userId={}", userId);
        return user;
    }

    /**
     * 회원 탈퇴를 처리한다.
     *
     * <p>처리 순서:
     * <ol>
     *   <li>사용자 조회 — 없으면 {@link UserErrorCode#USER_NOT_FOUND} 예외</li>
     *   <li>GUEST 상태 차단 — {@link UserErrorCode#GUEST_CANNOT_WITHDRAW} 예외</li>
     *   <li>이미 익명화된 경우 멱등하게 반환</li>
     *   <li>{@link User#withdraw()} 호출로 PII 즉시 파기</li>
     *   <li>{@code UserWithdrawn} Outbox event 기록</li>
     *   <li>트랜잭션 commit 이후 auth-service RT revoke 동기 호출 (best-effort)</li>
     * </ol>
     * </p>
     *
     * @param userId 탈퇴 처리할 사용자 ID
     * @throws BusinessException 사용자를 찾을 수 없는 경우 또는 GUEST 상태인 경우
     */
    @Transactional
    public void withdraw(final UUID userId) {
        Objects.requireNonNull(userId, "userId must not be null");

        final User user = this.userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(UserErrorCode.USER_NOT_FOUND));

        if (user.getAccountState() == AccountState.GUEST) {
            throw new BusinessException(UserErrorCode.GUEST_CANNOT_WITHDRAW);
        }

        if (user.isWithdrawn()) {
            // 이미 탈퇴 완료 — 멱등 처리
            log.info("이미 탈퇴 처리된 사용자 요청 무시 (idempotent): userId={}", userId);
            return;
        }

        user.withdraw();
        publishWithdrawEvent(user);
        log.info("회원 탈퇴 처리 완료: userId={}", userId);

        // 트랜잭션 commit 이후 auth-service RT revoke — best-effort (실패 시 ERROR log + metric)
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                authRevokePort.revokeAllRefreshTokens(userId);
            }
        });
    }

    /**
     * 신규 REGISTERED 사용자를 생성하고 저장한다.
     *
     * <p>email 이 null/blank 이면 REGISTERED 분기 CHECK 제약(email IS NOT NULL) 을 충족할 수 없으므로
     * 빈 문자열 fallback 대신 {@link UserErrorCode#EMAIL_REQUIRED} BusinessException 으로 거절한다.
     * provider 가 email 동의 응답을 제공하지 않은 경우 호출자(auth-service) 가 이 신호를 받아
     * 명시적 실패 경로로 처리해야 한다.</p>
     *
     * @param newUserId 발급된 UUIDv7
     * @param email     이메일 주소 (null/blank 금지)
     * @param nickname  초기 닉네임 (null 허용)
     * @return 저장된 {@link User}
     * @throws BusinessException email 이 null 이거나 blank 인 경우 ({@link UserErrorCode#EMAIL_REQUIRED})
     */
    private User createNewRegisteredUser(final UUID newUserId, final String email, final String nickname) {
        Objects.requireNonNull(newUserId, "newUserId");
        if (email == null || email.isBlank()) {
            throw new BusinessException(UserErrorCode.EMAIL_REQUIRED);
        }
        final User newUser = User.newRegistered(newUserId, email, nickname);
        return this.userRepository.save(newUser);
    }

    /**
     * Outbox 패턴으로 UserWithdrawn 이벤트를 발행한다.
     *
     * <p>트랜잭션 안에서만 호출해야 한다 (OutboxPublisher의 MANDATORY 전파 전략).
     * auth-service 가 이 이벤트를 consume 하여 eventual RT revoke 를 수행한다.</p>
     */
    private void publishWithdrawEvent(final User user) {
        final UserWithdrawnPayload payload = new UserWithdrawnPayload(
                user.getId(),
                OffsetDateTime.now(this.clock),
                "USER_REQUESTED"
        );
        final CloudEventEnvelope envelope = CloudEventEnvelope.of(
                this.uuidV7Generator.next().toString(),
                "/turtle/user-service",
                "turtle.user.withdrawn.v1",
                OffsetDateTime.now(this.clock),
                payload
        );
        this.outboxPublisher.publish(
                "User",
                user.getId().toString(),
                envelope,
                user.getId().toString(),
                null,
                null
        );
    }

    /**
     * Outbox 패턴으로 사용자 이벤트를 발행한다.
     *
     * <p>트랜잭션 안에서만 호출해야 한다 (OutboxPublisher의 MANDATORY 전파 전략).
     * Kafka 직접 발행을 수행하지 않으며, PollingOutboxRelay가 비동기로 처리한다.</p>
     */
    private void publishUserEvent(final User user, final String eventType) {
        UserEventPayload payload = new UserEventPayload(
            user.getId(),
            user.getAccountState().name(),
            user.getRole() != null ? user.getRole().name() : null,
            user.getNickname()
        );
        CloudEventEnvelope envelope = CloudEventEnvelope.of(
            this.uuidV7Generator.next().toString(),
            "/turtle/user-service",
            eventType,
            OffsetDateTime.now(this.clock),
            payload
        );
        this.outboxPublisher.publish(
            "User",
            user.getId().toString(),
            envelope,
            user.getId().toString(),
            null,
            null
        );
    }

    /**
     * 사용자 이벤트 페이로드 레코드.
     *
     * @param userId       사용자 ID
     * @param accountState 계정 상태
     * @param role         권한 (GUEST 상태에서는 null)
     * @param nickname     닉네임
     */
    public record UserEventPayload(UUID userId, String accountState, String role, String nickname) {}

    /**
     * 회원 탈퇴 이벤트 페이로드 레코드.
     *
     * @param userId      탈퇴한 사용자 ID
     * @param occurredAt  탈퇴 발생 시각
     * @param reason      탈퇴 사유 (고정값: USER_REQUESTED)
     */
    public record UserWithdrawnPayload(UUID userId, OffsetDateTime occurredAt, String reason) {}
}
