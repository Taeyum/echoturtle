package kr.echoturtle.user.application;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import kr.echoturtle.common.domain.UuidV7Generator;
import kr.echoturtle.common.event.CloudEventEnvelope;
import kr.echoturtle.common.event.OutboxPublisher;
import kr.echoturtle.common.web.BusinessException;
import kr.echoturtle.user.application.AuthRevokePort;
import kr.echoturtle.user.application.PromoteResult;
import kr.echoturtle.user.domain.AccountState;
import kr.echoturtle.user.domain.OAuthProvider;
import kr.echoturtle.user.domain.User;
import kr.echoturtle.user.domain.UserOAuthLink;
import kr.echoturtle.user.infrastructure.persistence.UserOAuthLinkRepository;
import kr.echoturtle.user.infrastructure.persistence.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.transaction.support.TransactionSynchronizationManager;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link UserCommandService} 유닛 테스트.
 *
 * <p>Happy:Edge:Negative = 40:30:30 분배.</p>
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("UserCommandService 유닛 테스트")
class UserCommandServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private UserOAuthLinkRepository oAuthLinkRepository;

    @Mock
    private UuidV7Generator uuidV7Generator;

    @Mock
    private OutboxPublisher outboxPublisher;

    @Mock
    private AuthRevokePort authRevokePort;

    private final Clock clock = Clock.fixed(Instant.parse("2026-05-10T00:00:00Z"), ZoneOffset.UTC);

    private UserCommandService sut;

    @BeforeEach
    void setUp() {
        this.sut = new UserCommandService(
            this.userRepository,
            this.oAuthLinkRepository,
            this.uuidV7Generator,
            this.outboxPublisher,
            this.clock,
            this.authRevokePort
        );
    }

    @Nested
    @DisplayName("createGuest() — 게스트 생성")
    class CreateGuest {

        @Test
        @DisplayName("Happy: 새 UUID를 발급하고 GUEST 상태 사용자를 저장한다")
        void happy_createGuest_savesGuestUser() {
            // given
            UUID id = UUID.randomUUID();
            when(uuidV7Generator.next()).thenReturn(id, UUID.randomUUID());
            when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

            // when
            User result = sut.createGuest();

            // then
            assertThat(result.getId()).isEqualTo(id);
            assertThat(result.getAccountState()).isEqualTo(AccountState.GUEST);
            verify(userRepository, times(1)).save(any(User.class));
        }

        @Test
        @DisplayName("Happy: 생성 후 Outbox에 user.created.v1 이벤트를 저장한다")
        void happy_createGuest_publishesCreatedEvent() {
            // given
            UUID id = UUID.randomUUID();
            when(uuidV7Generator.next()).thenReturn(id, UUID.randomUUID());
            when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

            // when
            sut.createGuest();

            // then
            ArgumentCaptor<CloudEventEnvelope> captor = ArgumentCaptor.forClass(CloudEventEnvelope.class);
            verify(outboxPublisher, times(1)).publish(
                any(), any(), captor.capture(), any(), any(), any()
            );
            assertThat(captor.getValue().type()).isEqualTo("user.created.v1");
        }

        @Test
        @DisplayName("Edge: save() 호출 시 반환된 User 객체를 그대로 반환한다")
        void edge_createGuest_returnsSavedEntity() {
            // given
            UUID id = UUID.randomUUID();
            User savedUser = User.newGuest(id, id);
            when(uuidV7Generator.next()).thenReturn(id, UUID.randomUUID());
            when(userRepository.save(any())).thenReturn(savedUser);

            // when
            User result = sut.createGuest();

            // then
            assertThat(result).isSameAs(savedUser);
        }

        @Test
        @DisplayName("Edge: 생성된 게스트는 role이 null이다")
        void edge_createGuest_roleIsNull() {
            // given
            UUID id = UUID.randomUUID();
            when(uuidV7Generator.next()).thenReturn(id, UUID.randomUUID());
            when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

            // when
            User result = sut.createGuest();

            // then
            assertThat(result.getRole()).isNull();
        }
    }

    @Nested
    @DisplayName("promoteOrCreate() — 사용자 승격 또는 신규 생성")
    class PromoteOrCreate {

        @Test
        @DisplayName("Happy: guestId가 있고 guest 사용자가 존재하면 REGISTERED로 승격하고 wasNewlyCreated=false를 반환한다")
        void happy_validGuestId_promotesGuest() {
            // given
            UUID guestId = UUID.randomUUID();
            UUID linkId = UUID.randomUUID();
            User guestUser = User.newGuest(guestId, guestId);

            when(oAuthLinkRepository.findByProviderAndProviderSub(OAuthProvider.GOOGLE, "google_sub_123"))
                .thenReturn(Optional.empty());
            when(userRepository.findById(guestId)).thenReturn(Optional.of(guestUser));
            when(uuidV7Generator.next()).thenReturn(linkId, UUID.randomUUID());
            when(oAuthLinkRepository.save(any(UserOAuthLink.class))).thenAnswer(inv -> inv.getArgument(0));

            // when
            PromoteResult result = sut.promoteOrCreate(guestId, OAuthProvider.GOOGLE, "google_sub_123",
                "hong@example.com", "홍길동");

            // then
            assertThat(result.user().getAccountState()).isEqualTo(AccountState.REGISTERED);
            assertThat(result.user().getNickname()).isEqualTo("홍길동");
            assertThat(result.user().getEmail()).isEqualTo("hong@example.com");
            assertThat(result.wasNewlyCreated()).isFalse();
            verify(oAuthLinkRepository, times(1)).save(any(UserOAuthLink.class));
            verify(userRepository, never()).save(any(User.class));
        }

        @Test
        @DisplayName("Happy: nickname이 null인 경우 승격은 성공하고 닉네임은 null로 유지된다")
        void happy_promoteOrCreate_nullNicknameIsAllowed() {
            // given
            UUID guestId = UUID.randomUUID();
            User guestUser = User.newGuest(guestId, guestId);

            when(oAuthLinkRepository.findByProviderAndProviderSub(OAuthProvider.GOOGLE, "sub"))
                .thenReturn(Optional.empty());
            when(userRepository.findById(guestId)).thenReturn(Optional.of(guestUser));
            when(uuidV7Generator.next()).thenReturn(UUID.randomUUID(), UUID.randomUUID());
            when(oAuthLinkRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            // when
            PromoteResult result = sut.promoteOrCreate(guestId, OAuthProvider.GOOGLE, "sub",
                "user@example.com", null);

            // then
            assertThat(result.user().getAccountState()).isEqualTo(AccountState.REGISTERED);
            assertThat(result.user().getNickname()).isNull();
            assertThat(result.wasNewlyCreated()).isFalse();
        }

        @Test
        @DisplayName("Happy: guestId == null이면 신규 REGISTERED 사용자를 생성하고 wasNewlyCreated=true를 반환한다")
        void happy_nullGuestId_createsNewRegisteredUser() {
            // given
            UUID newUserId = UUID.randomUUID();
            UUID linkId = UUID.randomUUID();

            when(oAuthLinkRepository.findByProviderAndProviderSub(OAuthProvider.KAKAO, "kakao_new_sub"))
                .thenReturn(Optional.empty());
            when(uuidV7Generator.next()).thenReturn(newUserId, linkId, UUID.randomUUID());
            when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
            when(oAuthLinkRepository.save(any(UserOAuthLink.class))).thenAnswer(inv -> inv.getArgument(0));

            // when
            PromoteResult result = sut.promoteOrCreate(null, OAuthProvider.KAKAO, "kakao_new_sub",
                "new@example.com", "새유저");

            // then
            assertThat(result.user().getAccountState()).isEqualTo(AccountState.REGISTERED);
            assertThat(result.user().getNickname()).isEqualTo("새유저");
            assertThat(result.wasNewlyCreated()).isTrue();
            verify(userRepository, times(1)).save(any(User.class));
            verify(oAuthLinkRepository, times(1)).save(any(UserOAuthLink.class));
        }

        @Test
        @DisplayName("Happy: (provider, externalId) 기존 연결이 있으면 기존 사용자를 반환하고 wasNewlyCreated=false를 반환한다")
        void happy_existingLink_returnsExistingUser() {
            // given
            UUID existingUserId = UUID.randomUUID();
            User existingUser = User.newGuest(existingUserId, existingUserId);
            existingUser.promote("existing@example.com", "기존유저");

            UserOAuthLink existingLink = UserOAuthLink.create(
                UUID.randomUUID(), existingUserId, OAuthProvider.GOOGLE, "existing_sub"
            );
            when(oAuthLinkRepository.findByProviderAndProviderSub(OAuthProvider.GOOGLE, "existing_sub"))
                .thenReturn(Optional.of(existingLink));
            when(userRepository.findById(existingUserId)).thenReturn(Optional.of(existingUser));

            // when
            PromoteResult result = sut.promoteOrCreate(UUID.randomUUID(), OAuthProvider.GOOGLE, "existing_sub",
                "another@example.com", "무시닉네임");

            // then — 기존 사용자를 그대로 반환, 신규 link/user 저장 없음
            assertThat(result.user().getId()).isEqualTo(existingUserId);
            assertThat(result.user().getAccountState()).isEqualTo(AccountState.REGISTERED);
            assertThat(result.wasNewlyCreated()).isFalse();
            verify(userRepository, never()).save(any(User.class));
            verify(oAuthLinkRepository, never()).save(any(UserOAuthLink.class));
        }

        @Test
        @DisplayName("Edge: guestId가 있으나 사용자가 없으면 신규 REGISTERED 사용자를 생성하고 wasNewlyCreated=true를 반환한다 (orphan guestId)")
        void edge_orphanGuestId_createsNewRegisteredUser() {
            // given
            UUID orphanGuestId = UUID.randomUUID();
            UUID newUserId = UUID.randomUUID();
            UUID linkId = UUID.randomUUID();

            when(oAuthLinkRepository.findByProviderAndProviderSub(OAuthProvider.NAVER, "naver_sub"))
                .thenReturn(Optional.empty());
            when(userRepository.findById(orphanGuestId)).thenReturn(Optional.empty());
            when(uuidV7Generator.next()).thenReturn(newUserId, linkId, UUID.randomUUID());
            when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
            when(oAuthLinkRepository.save(any(UserOAuthLink.class))).thenAnswer(inv -> inv.getArgument(0));

            // when
            PromoteResult result = sut.promoteOrCreate(orphanGuestId, OAuthProvider.NAVER, "naver_sub",
                "orphan@example.com", "신규닉네임");

            // then
            assertThat(result.user().getAccountState()).isEqualTo(AccountState.REGISTERED);
            assertThat(result.wasNewlyCreated()).isTrue();
            verify(userRepository, times(1)).save(any(User.class));
        }

        @Test
        @DisplayName("Edge: 이미 REGISTERED인 사용자(guestId로 조회)를 다시 승격하면 멱등하게 성공하고 wasNewlyCreated=false를 반환한다")
        void edge_promoteOrCreate_idempotentForAlreadyRegistered() {
            // given
            UUID userId = UUID.randomUUID();
            User alreadyRegistered = User.newGuest(userId, userId);
            alreadyRegistered.promote("existing@example.com", "기존닉네임");

            when(oAuthLinkRepository.findByProviderAndProviderSub(OAuthProvider.KAKAO, "kakao_sub"))
                .thenReturn(Optional.empty());
            when(userRepository.findById(userId)).thenReturn(Optional.of(alreadyRegistered));
            when(uuidV7Generator.next()).thenReturn(UUID.randomUUID(), UUID.randomUUID());
            when(oAuthLinkRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            // when
            PromoteResult result = sut.promoteOrCreate(userId, OAuthProvider.KAKAO, "kakao_sub",
                "new@example.com", "새닉네임");

            // then — 이미 REGISTERED이므로 닉네임/email은 변경되지 않음, promote 분기이므로 wasNewlyCreated=false
            assertThat(result.user().getAccountState()).isEqualTo(AccountState.REGISTERED);
            assertThat(result.user().getNickname()).isEqualTo("기존닉네임");
            assertThat(result.wasNewlyCreated()).isFalse();
        }

        @Test
        @DisplayName("Negative: 기존 OAuth link는 있으나 연결된 사용자가 없으면 USER_NOT_FOUND 예외를 던진다")
        void negative_existingLinkButUserMissing_throwsUserNotFound() {
            // given
            UUID orphanUserId = UUID.randomUUID();
            UserOAuthLink orphanLink = UserOAuthLink.create(
                UUID.randomUUID(), orphanUserId, OAuthProvider.GOOGLE, "dangling_sub"
            );
            when(oAuthLinkRepository.findByProviderAndProviderSub(OAuthProvider.GOOGLE, "dangling_sub"))
                .thenReturn(Optional.of(orphanLink));
            when(userRepository.findById(orphanUserId)).thenReturn(Optional.empty());

            // when / then
            assertThatThrownBy(() -> sut.promoteOrCreate(null, OAuthProvider.GOOGLE, "dangling_sub",
                null, null))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                    .isEqualTo(UserErrorCode.USER_NOT_FOUND));
        }

        @Test
        @DisplayName("Negative: provider가 null이면 NullPointerException을 던진다")
        void negative_nullProvider_throwsNpe() {
            assertThatThrownBy(() -> sut.promoteOrCreate(null, null, "sub", "email", "nick"))
                .isInstanceOf(NullPointerException.class);
        }

        @Test
        @DisplayName("Negative: externalId가 null이면 NullPointerException을 던진다")
        void negative_nullExternalId_throwsNpe() {
            assertThatThrownBy(() -> sut.promoteOrCreate(null, OAuthProvider.GOOGLE, null, "email", "nick"))
                .isInstanceOf(NullPointerException.class);
        }

        @Test
        @DisplayName("Negative: 신규 REGISTERED 진입 시 email이 null이면 EMAIL_REQUIRED 예외를 던진다")
        void negative_nullEmail_throwsEmailRequired() {
            when(oAuthLinkRepository.findByProviderAndProviderSub(any(), any())).thenReturn(Optional.empty());

            assertThatThrownBy(() ->
                sut.promoteOrCreate(null, OAuthProvider.GOOGLE, "ext-no-email", null, "닉네임"))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                    .isEqualTo(UserErrorCode.EMAIL_REQUIRED));

            verify(userRepository, never()).save(any(User.class));
            verify(oAuthLinkRepository, never()).save(any(UserOAuthLink.class));
        }

        @Test
        @DisplayName("Negative: 신규 REGISTERED 진입 시 email이 blank이면 EMAIL_REQUIRED 예외를 던진다")
        void negative_blankEmail_throwsEmailRequired() {
            when(oAuthLinkRepository.findByProviderAndProviderSub(any(), any())).thenReturn(Optional.empty());

            assertThatThrownBy(() ->
                sut.promoteOrCreate(null, OAuthProvider.GOOGLE, "ext-blank-email", "   ", "닉네임"))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                    .isEqualTo(UserErrorCode.EMAIL_REQUIRED));

            verify(userRepository, never()).save(any(User.class));
        }

        @Test
        @DisplayName("Edge: 기존 OAuth 연결 재사용 path 는 email이 null 이어도 정상 반환되고 wasNewlyCreated=false이다 (idempotent)")
        void edge_existingLink_nullEmailIgnored() {
            UUID existingUserId = UUID.randomUUID();
            UserOAuthLink existingLink = mock(UserOAuthLink.class);
            User existing = User.newRegistered(existingUserId, "old@example.com", "기존닉");
            when(existingLink.getUserId()).thenReturn(existingUserId);
            when(oAuthLinkRepository.findByProviderAndProviderSub(eq(OAuthProvider.GOOGLE), eq("ext-1")))
                .thenReturn(Optional.of(existingLink));
            when(userRepository.findById(existingUserId)).thenReturn(Optional.of(existing));

            PromoteResult result = sut.promoteOrCreate(null, OAuthProvider.GOOGLE, "ext-1", null, null);

            assertThat(result.user()).isSameAs(existing);
            assertThat(result.wasNewlyCreated()).isFalse();
            verify(userRepository, never()).save(any(User.class));
            verify(oAuthLinkRepository, never()).save(any(UserOAuthLink.class));
        }
    }

    @Nested
    @DisplayName("changeNickname() — 닉네임 변경")
    class ChangeNickname {

        @Test
        @DisplayName("Happy: REGISTERED 사용자의 닉네임을 변경하고 이벤트를 발행한다")
        void happy_changeNickname_updatesNickname() {
            // given
            UUID userId = UUID.randomUUID();
            User user = User.newGuest(userId, userId);
            user.promote("user@example.com", null);

            when(userRepository.findByIdForUpdate(userId)).thenReturn(Optional.of(user));
            when(uuidV7Generator.next()).thenReturn(UUID.randomUUID());

            // when
            User result = sut.changeNickname(userId, "새닉네임");

            // then
            assertThat(result.getNickname()).isEqualTo("새닉네임");
        }

        @Test
        @DisplayName("Edge: 닉네임 앞뒤 공백은 trim 처리된다")
        void edge_changeNickname_trimsWhitespace() {
            // given
            UUID userId = UUID.randomUUID();
            User user = User.newGuest(userId, userId);
            user.promote("user@example.com", null);

            when(userRepository.findByIdForUpdate(userId)).thenReturn(Optional.of(user));
            when(uuidV7Generator.next()).thenReturn(UUID.randomUUID());

            // when
            User result = sut.changeNickname(userId, "  공백포함닉네임  ");

            // then
            assertThat(result.getNickname()).isEqualTo("공백포함닉네임");
        }

        @Test
        @DisplayName("Negative: 사용자가 존재하지 않으면 USER_NOT_FOUND 예외를 던진다")
        void negative_changeNickname_throwsUserNotFound() {
            // given
            UUID userId = UUID.randomUUID();
            when(userRepository.findByIdForUpdate(userId)).thenReturn(Optional.empty());

            // when / then
            assertThatThrownBy(() -> sut.changeNickname(userId, "닉네임"))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                    .isEqualTo(UserErrorCode.USER_NOT_FOUND));
        }

        @Test
        @DisplayName("Negative: 닉네임이 null이면 NICKNAME_REQUIRED 예외를 던진다")
        void negative_changeNickname_throwsNicknameRequired_whenNull() {
            // given / when / then
            assertThatThrownBy(() -> sut.changeNickname(UUID.randomUUID(), null))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                    .isEqualTo(UserErrorCode.NICKNAME_REQUIRED));
        }

        @Test
        @DisplayName("Negative: 닉네임이 공백만이면 NICKNAME_REQUIRED 예외를 던진다")
        void negative_changeNickname_throwsNicknameRequired_whenBlank() {
            // given / when / then
            assertThatThrownBy(() -> sut.changeNickname(UUID.randomUUID(), "   "))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                    .isEqualTo(UserErrorCode.NICKNAME_REQUIRED));
        }
    }

    @Nested
    @DisplayName("withdraw() — 회원 탈퇴")
    class Withdraw {

        @org.junit.jupiter.api.BeforeEach
        void initTxSync() {
            // TransactionSynchronizationManager 초기화 — 유닛 테스트에서 afterCommit callback 등록 허용.
            // 이전 테스트에서 clear 가 누락된 경우(다른 nested class 와 격리되지 않은 잔여 상태)
            // initSynchronization() 이 IllegalStateException 을 던지므로 선제 clear.
            if (TransactionSynchronizationManager.isSynchronizationActive()) {
                TransactionSynchronizationManager.clearSynchronization();
            }
            TransactionSynchronizationManager.initSynchronization();
        }

        @org.junit.jupiter.api.AfterEach
        void clearTxSync() {
            TransactionSynchronizationManager.clearSynchronization();
        }

        @Test
        @DisplayName("Happy: REGISTERED 사용자 탈퇴 시 PII 가 익명화되고 Outbox 이벤트가 기록된다")
        void happy_registeredUser_withdraws_anonymizesAndPublishesEvent() {
            // given
            UUID userId = UUID.randomUUID();
            User user = User.newRegistered(userId, "hong@example.com", "홍길동");
            when(userRepository.findById(userId)).thenReturn(Optional.of(user));
            when(uuidV7Generator.next()).thenReturn(UUID.randomUUID());

            // when
            sut.withdraw(userId);

            // then
            assertThat(user.getEmail()).isNull();
            assertThat(user.getNickname()).isNull();
            assertThat(user.isWithdrawn()).isTrue();
            ArgumentCaptor<CloudEventEnvelope> captor = ArgumentCaptor.forClass(CloudEventEnvelope.class);
            verify(outboxPublisher, times(1)).publish(any(), any(), captor.capture(), any(), any(), any());
            assertThat(captor.getValue().type()).isEqualTo("turtle.user.withdrawn.v1");
        }

        @Test
        @DisplayName("Happy: 이미 탈퇴한 사용자 재탈퇴 요청 시 멱등하게 처리된다 (Outbox 미발행)")
        void happy_alreadyWithdrawn_idempotent_noEventPublished() {
            // given
            UUID userId = UUID.randomUUID();
            User user = User.newRegistered(userId, "hong@example.com", "홍길동");
            user.withdraw(); // 선처리 — 이미 익명화
            when(userRepository.findById(userId)).thenReturn(Optional.of(user));

            // when
            sut.withdraw(userId);

            // then — Outbox 이벤트 미발행
            verify(outboxPublisher, never()).publish(any(), any(), any(), any(), any(), any());
        }

        @Test
        @DisplayName("Edge: ADMIN 역할 사용자도 정상 탈퇴된다")
        void edge_adminUser_withdraws() {
            // given
            UUID userId = UUID.randomUUID();
            User user = User.newRegistered(userId, "admin@example.com", "관리자");
            user.grantAdminRole();
            when(userRepository.findById(userId)).thenReturn(Optional.of(user));
            when(uuidV7Generator.next()).thenReturn(UUID.randomUUID());

            // when
            sut.withdraw(userId);

            // then
            assertThat(user.isWithdrawn()).isTrue();
        }

        @Test
        @DisplayName("Negative: 사용자를 찾을 수 없으면 USER_NOT_FOUND 예외를 던진다")
        void negative_userNotFound_throwsException() {
            // given
            UUID userId = UUID.randomUUID();
            when(userRepository.findById(userId)).thenReturn(Optional.empty());

            // when / then
            assertThatThrownBy(() -> sut.withdraw(userId))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                    .isEqualTo(UserErrorCode.USER_NOT_FOUND));
        }

        @Test
        @DisplayName("Negative: GUEST 상태 사용자 탈퇴 시도 시 GUEST_CANNOT_WITHDRAW 예외를 던진다")
        void negative_guestUser_throwsGuestCannotWithdraw() {
            // given
            UUID userId = UUID.randomUUID();
            User guestUser = User.newGuest(userId, userId);
            when(userRepository.findById(userId)).thenReturn(Optional.of(guestUser));

            // when / then
            assertThatThrownBy(() -> sut.withdraw(userId))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                    .isEqualTo(UserErrorCode.GUEST_CANNOT_WITHDRAW));
            verify(outboxPublisher, never()).publish(any(), any(), any(), any(), any(), any());
        }

        @Test
        @DisplayName("Negative: userId 가 null 이면 NullPointerException 을 던진다")
        void negative_nullUserId_throwsNpe() {
            assertThatThrownBy(() -> sut.withdraw(null))
                .isInstanceOf(NullPointerException.class);
        }
    }
}
