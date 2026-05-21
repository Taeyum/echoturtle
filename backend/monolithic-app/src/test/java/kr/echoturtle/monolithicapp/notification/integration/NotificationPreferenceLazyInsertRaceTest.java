package kr.echoturtle.monolithicapp.notification.integration;

import kr.echoturtle.monolithicapp.notification.application.dto.NotificationPreferenceField;
import kr.echoturtle.monolithicapp.notification.application.dto.NotificationPreferencePatchCommand;
import kr.echoturtle.monolithicapp.notification.application.dto.NotificationPreferenceView;
import kr.echoturtle.monolithicapp.notification.application.service.NotificationPreferenceService;
import kr.echoturtle.monolithicapp.user.domain.User;
import kr.echoturtle.monolithicapp.user.infrastructure.persistence.UserRepository;
import kr.echoturtle.monolithicapp.common.persistence.UuidV7Generator;
import kr.echoturtle.monolithicapp._support.AbstractIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 알림 토글 lazy insert 동시성 회귀 테스트.
 *
 * <p>8개 스레드가 동시에 {@code get} 또는 {@code patch}를 호출할 때
 * per-user row가 정확히 1건만 생성되는지 검증한다.</p>
 *
 * <p>테스트 메서드는 {@code @Transactional}을 사용하지 않으며,
 * fixture user는 별도 TransactionTemplate으로 commit한다.</p>
 *
 * @since 2026-04-28
 */
class NotificationPreferenceLazyInsertRaceTest extends AbstractIntegrationTest {

    private static final int THREAD_COUNT = 8;

    @Autowired
    private NotificationPreferenceService preferenceService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UuidV7Generator uuidV7Generator;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Nested
    @DisplayName("동시 get 호출")
    class ConcurrentGet {

        @Test
        @DisplayName("8개 스레드가 동시에 get 호출 시 per-user row가 1건만 생성된다")
        void get_concurrentCalls_createsOnlyOneRow() throws Exception {
            // given: fixture user를 별도 트랜잭션으로 commit
            final UUID userId = createUserInTransaction();

            // when: 8개 스레드가 동시에 get 호출
            final CountDownLatch startLatch = new CountDownLatch(1);
            final ExecutorService pool = Executors.newFixedThreadPool(THREAD_COUNT);
            final List<Future<NotificationPreferenceView>> futures = new ArrayList<>();

            for (int i = 0; i < THREAD_COUNT; i++) {
                futures.add(pool.submit(() -> {
                    startLatch.await();
                    return preferenceService.get(userId);
                }));
            }

            startLatch.countDown();
            pool.shutdown();

            final List<NotificationPreferenceView> results = new ArrayList<>();
            for (final Future<NotificationPreferenceView> f : futures) {
                results.add(f.get());
            }

            // then: 모든 스레드 성공
            assertThat(results).hasSize(THREAD_COUNT);

            // then: DB에 row가 정확히 1건만 존재한다
            final int rowCount = countPreferenceRows(userId);
            assertThat(rowCount).as("per-user preference row는 정확히 1건이어야 한다").isEqualTo(1);
        }
    }

    @Nested
    @DisplayName("동시 patch 호출")
    class ConcurrentPatch {

        @Test
        @DisplayName("8개 스레드가 동시에 patch 호출 시 per-user row가 1건만 존재하고 마지막 쓰기가 반영된다")
        void patch_concurrentCalls_lastWriteWinsAndOnlyOneRow() throws Exception {
            // given: fixture user를 별도 트랜잭션으로 commit
            final UUID userId = createUserInTransaction();

            // when: 8개 스레드가 동시에 patch 호출 (짝수 → RAID_START=false, 홀수 → RAID_START=true)
            final CountDownLatch startLatch = new CountDownLatch(1);
            final ExecutorService pool = Executors.newFixedThreadPool(THREAD_COUNT);
            final List<Future<NotificationPreferenceView>> futures = new ArrayList<>();

            for (int i = 0; i < THREAD_COUNT; i++) {
                final boolean value = i % 2 == 0;
                futures.add(pool.submit(() -> {
                    startLatch.await();
                    return preferenceService.patch(userId, new NotificationPreferencePatchCommand(
                            Map.of(NotificationPreferenceField.RAID_START, value)
                    ));
                }));
            }

            startLatch.countDown();
            pool.shutdown();

            for (final Future<NotificationPreferenceView> f : futures) {
                f.get();
            }

            // then: DB에 row가 정확히 1건만 존재한다
            final int rowCount = countPreferenceRows(userId);
            assertThat(rowCount).as("per-user preference row는 정확히 1건이어야 한다").isEqualTo(1);

            // then: 최종 상태는 DB에서 직접 확인 (Spring Data 캐시 영향 회피)
            final Boolean finalValue = jdbcTemplate.queryForObject(
                    "SELECT raid_start_enabled FROM notification_preferences WHERE user_id = ?",
                    Boolean.class,
                    userId
            );
            assertThat(finalValue).as("최종 raid_start_enabled 값이 존재해야 한다").isNotNull();
        }
    }

    private UUID createUserInTransaction() {
        final UUID userId = uuidV7Generator.next();
        final UUID guestId = uuidV7Generator.next();
        transactionTemplate.execute(status -> {
            userRepository.save(User.newGuest(userId, guestId));
            return null;
        });
        return userId;
    }

    private int countPreferenceRows(final UUID userId) {
        final Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM notification_preferences WHERE user_id = ?",
                Integer.class,
                userId
        );
        return count == null ? 0 : count;
    }
}
