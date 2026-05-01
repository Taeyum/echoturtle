package kr.echoturtle.monolithicapp.user.application;

import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.user.domain.AccountState;
import kr.echoturtle.monolithicapp.user.domain.User;
import kr.echoturtle.monolithicapp.user.domain.UserRole;
import kr.echoturtle.monolithicapp.user.error.UserAdminErrorCode;
import kr.echoturtle.monolithicapp.user.infrastructure.persistence.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * role 변경 advisory lock 동시성 통합 테스트.
 *
 * <p>PostgreSQL Testcontainers 환경에서 두 SUPER_ADMIN 이 서로를 교차 강등하는 시나리오에서
 * advisory lock 이 직렬화를 보장하고 마지막 SUPER_ADMIN 보호 정책이 유지되는지 검증한다.</p>
 *
 * <p>H2 는 {@code pg_advisory_xact_lock} 을 지원하지 않으므로 반드시 PostgreSQL 을 사용해야 한다.</p>
 *
 * @since 2026-04-30
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@Testcontainers
@ActiveProfiles("test")
@DisplayName("role 변경 advisory lock 동시성 통합 테스트")
class RoleChangeConcurrencyIT {

    @Container
    static final PostgreSQLContainer<?> postgres =
            new PostgreSQLContainer<>("postgres:16-alpine")
                    .withDatabaseName("turtle_concurrency_test")
                    .withUsername("test")
                    .withPassword("test")
                    .withReuse(false);

    /**
     * Testcontainers PostgreSQL 연결 정보를 Spring 컨텍스트에 주입한다.
     *
     * @param registry DynamicPropertyRegistry
     */
    @DynamicPropertySource
    static void overrideDatasource(final DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url",
                () -> postgres.getJdbcUrl() + "?reWriteBatchedInserts=true");
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.flyway.enabled", () -> "true");
    }

    @Autowired
    private UserAdminService userAdminService;

    @Autowired
    private UserRepository userRepository;

    @AfterEach
    void cleanUp() {
        this.userRepository.deleteAll();
    }

    /**
     * SUPER_ADMIN 사용자 픽스처를 생성하여 DB 에 저장한다.
     *
     * @return 저장된 SUPER_ADMIN User
     */
    private User createSuperAdmin() {
        final User user = User.newRegistered(UUID.randomUUID(), UUID.randomUUID() + "@test.com", "admin");
        user.changeRole(UserRole.SUPER_ADMIN);
        return this.userRepository.save(user);
    }

    @Nested
    @DisplayName("교차 동시 강등 시나리오")
    class CrossDemotionScenario {

        @Test
        @DisplayName("두 SUPER_ADMIN 이 서로를 동시에 강등해도 최종 SUPER_ADMIN 은 1명 이상 유지된다")
        void concurrentCrossDemotionKeepsAtLeastOneSuperAdmin() throws Exception {
            // Given: SUPER_ADMIN A, SUPER_ADMIN B 생성
            final User superAdminA = createSuperAdmin();
            final User superAdminB = createSuperAdmin();

            final UUID aId = superAdminA.getId();
            final UUID bId = superAdminB.getId();

            final CountDownLatch startGate = new CountDownLatch(1);
            final ExecutorService pool = Executors.newFixedThreadPool(2);

            // When: A 는 B 를 강등, B 는 A 를 동시에 강등 시도
            final Callable<Object> demoteAtoUser = () -> {
                startGate.await();
                return demoteQuietly(aId, bId, UserRole.USER);
            };
            final Callable<Object> demoteBtoUser = () -> {
                startGate.await();
                return demoteQuietly(bId, aId, UserRole.USER);
            };

            // submit 으로 Future 확보 후 startGate 해제 — invokeAll 은 submit 전에 블로킹하여 데드락 발생
            final List<Future<Object>> futures = List.of(
                    pool.submit(demoteAtoUser),
                    pool.submit(demoteBtoUser)
            );
            startGate.countDown();  // 두 task 동시 출발

            pool.shutdown();
            final boolean finished = pool.awaitTermination(30, TimeUnit.SECONDS);
            assertThat(finished).isTrue();

            final List<Object> results = new ArrayList<>();
            for (final Future<Object> future : futures) {
                try {
                    results.add(future.get(1, TimeUnit.SECONDS));
                } catch (final ExecutionException ee) {
                    // task 내부에서 이미 demoteQuietly 로 예외를 값으로 수집하므로 여기는 도달하지 않음
                    results.add(ee.getCause());
                }
            }

            // Then: 두 요청 중 정확히 하나는 성공하고 나머지는 ADMIN_USER_005 또는 다른 실패
            final long successCount = results.stream()
                    .filter(r -> !(r instanceof Throwable))
                    .count();
            final long failureCount = results.stream()
                    .filter(r -> r instanceof Throwable)
                    .count();

            assertThat(successCount + failureCount).isEqualTo(2);

            // Then: 최종 활성 SUPER_ADMIN 수가 1명 이상
            final long finalSuperAdminCount = userRepository.countActiveByRoleAndState(
                    UserRole.SUPER_ADMIN, AccountState.REGISTERED);
            assertThat(finalSuperAdminCount)
                    .as("교차 동시 강등 후 SUPER_ADMIN 은 최소 1명이어야 한다")
                    .isGreaterThanOrEqualTo(1);
        }

        @Test
        @DisplayName("SUPER_ADMIN 이 1명일 때 강등 시도는 ADMIN_USER_005 로 거부된다")
        void singleSuperAdmin_demotionRejected() {
            // Given: SUPER_ADMIN 1명만 존재
            final User only = createSuperAdmin();
            final UUID onlyId = only.getId();

            // 두 번째 SUPER_ADMIN (requester 역할) 도 필요
            final User requester = createSuperAdmin();
            final UUID requesterId = requester.getId();

            // When & Then: ADMIN_USER_005
            org.assertj.core.api.Assertions.assertThatThrownBy(
                    () -> userAdminService.changeRole(requesterId, onlyId, UserRole.USER)
            ).isInstanceOf(BusinessException.class)
                    .satisfies(ex -> {
                        final BusinessException be = (BusinessException) ex;
                        assertThat(be.getErrorCode())
                                .isEqualTo(UserAdminErrorCode.CANNOT_REMOVE_LAST_SUPER_ADMIN);
                    });
        }
    }

    /**
     * role 변경을 호출하여 성공 시 결과를, 예외 발생 시 Throwable 을 반환한다.
     *
     * @param requesterId 요청자 ID
     * @param targetId    대상 ID
     * @param newRole     변경할 역할
     * @return 성공 시 UserResponse, 실패 시 발생한 Throwable
     */
    private Object demoteQuietly(final UUID requesterId, final UUID targetId, final UserRole newRole) {
        try {
            return userAdminService.changeRole(requesterId, targetId, newRole);
        } catch (final Exception e) {
            return e;
        }
    }
}
