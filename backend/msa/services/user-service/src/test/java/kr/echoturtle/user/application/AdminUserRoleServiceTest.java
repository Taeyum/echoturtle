package kr.echoturtle.user.application;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import kr.echoturtle.common.domain.UuidV7Generator;
import kr.echoturtle.common.event.CloudEventEnvelope;
import kr.echoturtle.common.event.OutboxPublisher;
import kr.echoturtle.common.web.BusinessException;
import kr.echoturtle.user.application.dto.AdminUserRoleChangeResult;
import kr.echoturtle.user.domain.AccountState;
import kr.echoturtle.user.domain.User;
import kr.echoturtle.user.domain.UserRole;
import kr.echoturtle.user.infrastructure.persistence.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link AdminUserRoleService} 유닛 테스트.
 *
 * <p>Happy:Edge:Negative = 40:30:30 분배.
 * advisory lock, actor revalidation, 마지막 SUPER_ADMIN 보호, Outbox event 발행을 검증한다.</p>
 *
 * @since 2026-05-19
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("AdminUserRoleService 유닛 테스트")
class AdminUserRoleServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private UuidV7Generator uuidV7Generator;
    @Mock
    private OutboxPublisher outboxPublisher;
    @Mock
    private EntityManager entityManager;
    @Mock
    private RestClient authServiceClient;

    private AdminUserRoleService sut;
    private MeterRegistry meterRegistry;

    private static final UUID ACTOR_ID = UUID.randomUUID();
    private static final UUID TARGET_ID = UUID.randomUUID();
    private static final Clock FIXED_CLOCK = Clock.fixed(Instant.parse("2026-05-19T00:00:00Z"), ZoneOffset.UTC);

    @BeforeEach
    void setUp() {
        this.meterRegistry = new SimpleMeterRegistry();
        this.sut = new AdminUserRoleService(
                this.userRepository,
                this.uuidV7Generator,
                this.outboxPublisher,
                this.entityManager,
                this.authServiceClient,
                FIXED_CLOCK,
                this.meterRegistry
        );

        // TransactionSynchronizationManager 초기화 (afterCommit 등록만 검증, 실제 commit 없음)
        TransactionSynchronizationManager.initSynchronization();
    }

    @BeforeEach
    void tearDown() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    // ─── 공통 Mock User 팩토리 ────────────────────────────────────────────────

    private User superAdminUser(final UUID id) {
        final User u = User.newRegistered(id, id + "@example.com", "슈퍼관리자");
        u.grantSuperAdminRole();
        return u;
    }

    private User adminUser(final UUID id) {
        final User u = User.newRegistered(id, id + "@example.com", "관리자");
        u.grantAdminRole();
        return u;
    }

    private User regularUser(final UUID id) {
        return User.newRegistered(id, id + "@example.com", "일반사용자");
    }

    private Query mockAdvisoryLockQuery() {
        final Query mockQuery = mock(Query.class);
        when(this.entityManager.createNativeQuery(contains("pg_advisory_xact_lock")))
                .thenReturn(mockQuery);
        when(mockQuery.setParameter(anyString(), any())).thenReturn(mockQuery);
        when(mockQuery.getSingleResult()).thenReturn(null);
        return mockQuery;
    }

    // ─── Happy Path ──────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: 정상 역할 변경")
    class Happy {

        @Test
        @DisplayName("SUPER_ADMIN actor 가 ADMIN → SUPER_ADMIN 승격 시 성공한다")
        void changeRole_adminToSuperAdmin_success() {
            // given
            final User actor = superAdminUser(ACTOR_ID);
            final User target = adminUser(TARGET_ID);
            mockAdvisoryLockQuery();
            when(userRepository.findById(ACTOR_ID)).thenReturn(Optional.of(actor));
            when(userRepository.findById(TARGET_ID)).thenReturn(Optional.of(target));
            when(uuidV7Generator.next()).thenReturn(UUID.randomUUID());

            // when
            final AdminUserRoleChangeResult result = sut.changeRole(ACTOR_ID, TARGET_ID, UserRole.SUPER_ADMIN);

            // then
            assertThat(result.previousRole()).isEqualTo(UserRole.ADMIN);
            assertThat(result.newRole()).isEqualTo(UserRole.SUPER_ADMIN);
            assertThat(result.targetUserId()).isEqualTo(TARGET_ID);
            assertThat(result.refreshTokenRevocationRequested()).isTrue();
            assertThat(target.getRole()).isEqualTo(UserRole.SUPER_ADMIN);
        }

        @Test
        @DisplayName("SUPER_ADMIN → ADMIN 강등 시 다른 SUPER_ADMIN 존재하면 성공한다")
        void changeRole_superAdminToAdmin_withRemainingSuperAdmin_success() {
            // given
            final User actor = superAdminUser(ACTOR_ID);
            final User target = superAdminUser(TARGET_ID);
            mockAdvisoryLockQuery();
            when(userRepository.findById(ACTOR_ID)).thenReturn(Optional.of(actor));
            when(userRepository.findById(TARGET_ID)).thenReturn(Optional.of(target));
            when(userRepository.countActiveSuperAdminExcluding(TARGET_ID)).thenReturn(1L);
            when(uuidV7Generator.next()).thenReturn(UUID.randomUUID());

            // when
            final AdminUserRoleChangeResult result = sut.changeRole(ACTOR_ID, TARGET_ID, UserRole.ADMIN);

            // then
            assertThat(result.previousRole()).isEqualTo(UserRole.SUPER_ADMIN);
            assertThat(result.newRole()).isEqualTo(UserRole.ADMIN);
            assertThat(target.getRole()).isEqualTo(UserRole.ADMIN);
        }

        @Test
        @DisplayName("USER → ADMIN 승격 시 성공한다")
        void changeRole_userToAdmin_success() {
            // given
            final User actor = superAdminUser(ACTOR_ID);
            final User target = regularUser(TARGET_ID);
            mockAdvisoryLockQuery();
            when(userRepository.findById(ACTOR_ID)).thenReturn(Optional.of(actor));
            when(userRepository.findById(TARGET_ID)).thenReturn(Optional.of(target));
            when(uuidV7Generator.next()).thenReturn(UUID.randomUUID());

            // when
            final AdminUserRoleChangeResult result = sut.changeRole(ACTOR_ID, TARGET_ID, UserRole.ADMIN);

            // then
            assertThat(result.previousRole()).isEqualTo(UserRole.USER);
            assertThat(result.newRole()).isEqualTo(UserRole.ADMIN);
        }

        @Test
        @DisplayName("역할 변경 성공 시 success 메트릭이 증가한다")
        void changeRole_success_incrementsSuccessCounter() {
            // given
            final User actor = superAdminUser(ACTOR_ID);
            final User target = adminUser(TARGET_ID);
            mockAdvisoryLockQuery();
            when(userRepository.findById(ACTOR_ID)).thenReturn(Optional.of(actor));
            when(userRepository.findById(TARGET_ID)).thenReturn(Optional.of(target));
            when(uuidV7Generator.next()).thenReturn(UUID.randomUUID());

            // when
            sut.changeRole(ACTOR_ID, TARGET_ID, UserRole.SUPER_ADMIN);

            // then
            assertThat(meterRegistry.counter("admin.role-change.success").count()).isEqualTo(1.0);
        }

        @Test
        @DisplayName("역할 변경 성공 시 Outbox event 가 발행된다")
        void changeRole_success_publishesOutboxEvent() {
            // given
            final User actor = superAdminUser(ACTOR_ID);
            final User target = adminUser(TARGET_ID);
            mockAdvisoryLockQuery();
            when(userRepository.findById(ACTOR_ID)).thenReturn(Optional.of(actor));
            when(userRepository.findById(TARGET_ID)).thenReturn(Optional.of(target));
            when(uuidV7Generator.next()).thenReturn(UUID.randomUUID());

            // when
            sut.changeRole(ACTOR_ID, TARGET_ID, UserRole.SUPER_ADMIN);

            // then
            verify(outboxPublisher).publish(
                    eq("User"),
                    eq(TARGET_ID.toString()),
                    eq("turtle.user.admin-role-changed.v1"),
                    any(CloudEventEnvelope.class),
                    eq(TARGET_ID.toString()),
                    any(),
                    any()
            );
        }
    }

    // ─── Edge Case ───────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 경계 케이스")
    class Edge {

        @Test
        @DisplayName("마지막 SUPER_ADMIN 강등 시도 시 ADMIN_USER_004 예외가 발생한다")
        void changeRole_lastSuperAdmin_throwsAdmin004() {
            // given
            final User actor = superAdminUser(ACTOR_ID);
            final User target = superAdminUser(TARGET_ID);
            mockAdvisoryLockQuery();
            when(userRepository.findById(ACTOR_ID)).thenReturn(Optional.of(actor));
            when(userRepository.findById(TARGET_ID)).thenReturn(Optional.of(target));
            when(userRepository.countActiveSuperAdminExcluding(TARGET_ID)).thenReturn(0L);

            // when / then
            assertThatThrownBy(() -> sut.changeRole(ACTOR_ID, TARGET_ID, UserRole.ADMIN))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(AdminUserErrorCode.ADMIN_USER_004));

            assertThat(meterRegistry.counter("admin.role-change.failure.last-admin-protected").count())
                    .isEqualTo(1.0);
        }

        @Test
        @DisplayName("동일 역할로 변경 시도 시 ADMIN_USER_003 예외가 발생한다")
        void changeRole_sameRole_throwsAdmin003() {
            // given
            final User actor = superAdminUser(ACTOR_ID);
            final User target = adminUser(TARGET_ID);
            mockAdvisoryLockQuery();
            when(userRepository.findById(ACTOR_ID)).thenReturn(Optional.of(actor));
            when(userRepository.findById(TARGET_ID)).thenReturn(Optional.of(target));

            // when / then
            assertThatThrownBy(() -> sut.changeRole(ACTOR_ID, TARGET_ID, UserRole.ADMIN))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(AdminUserErrorCode.ADMIN_USER_003));
        }

        @Test
        @DisplayName("SUPER_ADMIN 이 아닌 다른 role 간 강등은 마지막 SUPER_ADMIN 검증을 건너뛴다")
        void changeRole_nonSuperAdminDemotion_skipsLastAdminCheck() {
            // given — ADMIN → USER 강등 시 countActiveSuperAdminExcluding 미호출
            final User actor = superAdminUser(ACTOR_ID);
            final User target = adminUser(TARGET_ID);
            mockAdvisoryLockQuery();
            when(userRepository.findById(ACTOR_ID)).thenReturn(Optional.of(actor));
            when(userRepository.findById(TARGET_ID)).thenReturn(Optional.of(target));
            when(uuidV7Generator.next()).thenReturn(UUID.randomUUID());

            // when
            sut.changeRole(ACTOR_ID, TARGET_ID, UserRole.USER);

            // then — countActiveSuperAdminExcluding 미호출 검증
            verify(userRepository, never()).countActiveSuperAdminExcluding(any());
        }

        @Test
        @DisplayName("actor 가 자기 자신 변경 시도 시 ADMIN_USER_001 예외가 발생한다")
        void changeRole_selfTarget_throwsAdmin001() {
            // given — actorId == targetId
            final User actor = superAdminUser(ACTOR_ID);
            mockAdvisoryLockQuery();
            when(userRepository.findById(ACTOR_ID)).thenReturn(Optional.of(actor));

            // when / then
            assertThatThrownBy(() -> sut.changeRole(ACTOR_ID, ACTOR_ID, UserRole.ADMIN))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(AdminUserErrorCode.ADMIN_USER_001));
        }

        @Test
        @DisplayName("익명화된 사용자 대상 역할 변경 시 ADMIN_USER_002 예외가 발생한다")
        void changeRole_anonymizedTarget_throwsAdmin002() {
            // given
            final User actor = superAdminUser(ACTOR_ID);
            final User target = regularUser(TARGET_ID);
            target.anonymize();
            mockAdvisoryLockQuery();
            when(userRepository.findById(ACTOR_ID)).thenReturn(Optional.of(actor));
            when(userRepository.findById(TARGET_ID)).thenReturn(Optional.of(target));

            // when / then
            assertThatThrownBy(() -> sut.changeRole(ACTOR_ID, TARGET_ID, UserRole.ADMIN))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(AdminUserErrorCode.ADMIN_USER_002));
        }
    }

    // ─── Negative ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: 실패 케이스")
    class Negative {

        @Test
        @DisplayName("actor DB role 이 SUPER_ADMIN 이 아닌 경우 ADMIN_ACTOR_REVALIDATION_FAILED 예외가 발생한다")
        void changeRole_actorNotSuperAdmin_throwsRevalidationFailed() {
            // given — actor 가 ADMIN 역할
            final User actor = adminUser(ACTOR_ID);
            when(userRepository.findById(ACTOR_ID)).thenReturn(Optional.of(actor));

            // when / then
            assertThatThrownBy(() -> sut.changeRole(ACTOR_ID, TARGET_ID, UserRole.USER))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(AdminUserErrorCode.ADMIN_ACTOR_REVALIDATION_FAILED));
        }

        @Test
        @DisplayName("actor 가 DB 에 존재하지 않으면 ADMIN_ACTOR_REVALIDATION_FAILED 예외가 발생한다")
        void changeRole_actorNotFound_throwsRevalidationFailed() {
            // given
            when(userRepository.findById(ACTOR_ID)).thenReturn(Optional.empty());

            // when / then
            assertThatThrownBy(() -> sut.changeRole(ACTOR_ID, TARGET_ID, UserRole.ADMIN))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(AdminUserErrorCode.ADMIN_ACTOR_REVALIDATION_FAILED));
        }

        @Test
        @DisplayName("target 이 DB 에 존재하지 않으면 ADMIN_USER_006 예외가 발생한다")
        void changeRole_targetNotFound_throwsAdmin006() {
            // given
            final User actor = superAdminUser(ACTOR_ID);
            mockAdvisoryLockQuery();
            when(userRepository.findById(ACTOR_ID)).thenReturn(Optional.of(actor));
            when(userRepository.findById(TARGET_ID)).thenReturn(Optional.empty());

            // when / then
            assertThatThrownBy(() -> sut.changeRole(ACTOR_ID, TARGET_ID, UserRole.ADMIN))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(AdminUserErrorCode.ADMIN_USER_006));
        }

        @Test
        @DisplayName("actorId 가 null 이면 NullPointerException 이 발생한다 (Fail Fast)")
        void changeRole_nullActorId_throwsNpe() {
            assertThatThrownBy(() -> sut.changeRole(null, TARGET_ID, UserRole.ADMIN))
                    .isInstanceOf(NullPointerException.class);
        }

        @Test
        @DisplayName("targetId 가 null 이면 NullPointerException 이 발생한다 (Fail Fast)")
        void changeRole_nullTargetId_throwsNpe() {
            assertThatThrownBy(() -> sut.changeRole(ACTOR_ID, null, UserRole.ADMIN))
                    .isInstanceOf(NullPointerException.class);
        }

        @Test
        @DisplayName("newRole 이 null 이면 NullPointerException 이 발생한다 (Fail Fast)")
        void changeRole_nullNewRole_throwsNpe() {
            assertThatThrownBy(() -> sut.changeRole(ACTOR_ID, TARGET_ID, null))
                    .isInstanceOf(NullPointerException.class);
        }

        @Test
        @DisplayName("역할 변경 성공 후 RT revoke 실패 시 auth-revoke-failure 메트릭이 증가한다")
        void changeRole_authRevokeFailure_incrementsFailureCounter() {
            // given
            final User actor = superAdminUser(ACTOR_ID);
            final User target = adminUser(TARGET_ID);
            mockAdvisoryLockQuery();
            when(userRepository.findById(ACTOR_ID)).thenReturn(Optional.of(actor));
            when(userRepository.findById(TARGET_ID)).thenReturn(Optional.of(target));
            when(uuidV7Generator.next()).thenReturn(UUID.randomUUID());

            // auth-service client mock — RestClientException 발생 시뮬레이션
            final RestClient.RequestHeadersUriSpec uriSpec = mock(RestClient.RequestHeadersUriSpec.class);
            final RestClient.RequestHeadersSpec headersSpec = mock(RestClient.RequestHeadersSpec.class);
            final RestClient.ResponseSpec responseSpec = mock(RestClient.ResponseSpec.class);
            when(authServiceClient.delete()).thenReturn(uriSpec);
            when(uriSpec.uri(anyString(), any(Object.class))).thenReturn(headersSpec);
            when(headersSpec.retrieve()).thenReturn(responseSpec);
            when(responseSpec.toBodilessEntity()).thenThrow(new RestClientException("connection refused"));

            // when — changeRole 은 성공, afterCommit 내 revoke 만 실패
            sut.changeRole(ACTOR_ID, TARGET_ID, UserRole.SUPER_ADMIN);

            // afterCommit 을 직접 실행 (테스트 환경에서 트랜잭션 실제 commit 없음)
            TransactionSynchronizationManager.getSynchronizations().forEach(sync -> sync.afterCommit());

            // then
            assertThat(meterRegistry.counter("admin.role-change.auth-revoke-failure").count())
                    .isEqualTo(1.0);
        }

        @Test
        @DisplayName("역할 변경 성공 후 RT revoke 성공 시 auth-revoke-failure 메트릭이 증가하지 않는다")
        void changeRole_authRevokeSuccess_noFailureMetric() {
            // given
            final User actor = superAdminUser(ACTOR_ID);
            final User target = adminUser(TARGET_ID);
            mockAdvisoryLockQuery();
            when(userRepository.findById(ACTOR_ID)).thenReturn(Optional.of(actor));
            when(userRepository.findById(TARGET_ID)).thenReturn(Optional.of(target));
            when(uuidV7Generator.next()).thenReturn(UUID.randomUUID());

            final RestClient.RequestHeadersUriSpec uriSpec = mock(RestClient.RequestHeadersUriSpec.class);
            final RestClient.RequestHeadersSpec headersSpec = mock(RestClient.RequestHeadersSpec.class);
            final RestClient.ResponseSpec responseSpec = mock(RestClient.ResponseSpec.class);
            when(authServiceClient.delete()).thenReturn(uriSpec);
            when(uriSpec.uri(anyString(), any(Object.class))).thenReturn(headersSpec);
            when(headersSpec.retrieve()).thenReturn(responseSpec);
            when(responseSpec.toBodilessEntity()).thenReturn(null);

            // when
            sut.changeRole(ACTOR_ID, TARGET_ID, UserRole.SUPER_ADMIN);
            TransactionSynchronizationManager.getSynchronizations().forEach(sync -> sync.afterCommit());

            // then
            assertThat(meterRegistry.counter("admin.role-change.auth-revoke-failure").count())
                    .isEqualTo(0.0);
        }
    }
}
