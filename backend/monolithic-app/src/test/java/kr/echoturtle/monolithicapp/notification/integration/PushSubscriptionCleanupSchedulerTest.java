package kr.echoturtle.monolithicapp.notification.integration;

import kr.echoturtle.monolithicapp._support.AbstractIntegrationTest;
import kr.echoturtle.monolithicapp.notification.infrastructure.persistence.PushSubscriptionJpaRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 푸시 구독 만료 cleanup 통합 테스트.
 *
 * <p>실제 PostgreSQL Testcontainer 를 사용하여 {@link PushSubscriptionJpaRepository#markDisabledForExpired}
 * JPQL 업데이트 쿼리가 만료/미만료/비활성 row 를 올바르게 분류하는지 검증한다.</p>
 *
 * <p>{@code @SchedulerLock} 의 lockAtLeastFor 제약을 우회하기 위해 스케줄러를 경유하지 않고
 * 레포지토리 쿼리를 {@link TransactionTemplate} 으로 직접 실행한다.</p>
 *
 * @since 2026-05-07
 */
class PushSubscriptionCleanupSchedulerTest extends AbstractIntegrationTest {

    @Autowired
    private PushSubscriptionJpaRepository pushSubscriptionJpaRepository;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private UUID userId;

    @BeforeEach
    void setUp() {
        this.userId = UUID.randomUUID();
        insertUser(this.userId);
    }

    @AfterEach
    void tearDown() {
        this.jdbcTemplate.update(
                "DELETE FROM notification_push_subscriptions WHERE user_id = ?::uuid", this.userId.toString());
        this.jdbcTemplate.update("DELETE FROM users WHERE id = ?::uuid", this.userId.toString());
    }

    private void insertUser(final UUID id) {
        this.jdbcTemplate.update("""
                INSERT INTO users (id, account_state, role, email, nickname, promoted_at, last_active_at, created_at, updated_at)
                VALUES (?::uuid, 'REGISTERED', 'USER', ?::text, ?::text, NOW(), NOW(), NOW(), NOW())
                """,
                id.toString(),
                "pct-" + id + "@t.local",
                "ct-" + id.toString().substring(0, 8));
    }

    /**
     * 푸시 구독 row 를 직접 삽입한다.
     *
     * @param id         구독 ID
     * @param expiresAt  만료 시각; null 이면 NULL 저장
     * @param disabledAt 비활성화 시각; null 이면 NULL 저장
     */
    private void insertSubscription(
            final UUID id,
            final Instant expiresAt,
            final Instant disabledAt) {
        this.jdbcTemplate.update("""
                INSERT INTO notification_push_subscriptions
                    (id, user_id, endpoint, p256dh, auth, expires_at,
                     failure_count, last_failed_at, disabled_at, version, created_at, updated_at)
                VALUES (?::uuid, ?::uuid, ?, ?, ?, ?, 0, NULL, ?, 0, NOW(), NOW())
                """,
                id.toString(), this.userId.toString(),
                "https://fcm.googleapis.com/fcm/send/" + id,
                "p256dhvalue", "authvalue",
                expiresAt == null ? null : Timestamp.from(expiresAt),
                disabledAt == null ? null : Timestamp.from(disabledAt)
        );
    }

    /**
     * {@link PushSubscriptionJpaRepository#markDisabledForExpired} 를 트랜잭션 내에서 실행한다.
     *
     * @param now 만료 기준 시각
     * @return 변경된 row 수
     */
    private int runMarkDisabledForExpired(final OffsetDateTime now) {
        return transactionTemplate.execute(status ->
                this.pushSubscriptionJpaRepository.markDisabledForExpired(now));
    }

    private boolean isDisabled(final UUID subscriptionId) {
        final Integer count = this.jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM notification_push_subscriptions WHERE id = ?::uuid AND disabled_at IS NOT NULL",
                Integer.class, subscriptionId.toString());
        return count != null && count > 0;
    }

    @Nested
    @DisplayName("만료된 구독 처리")
    class ExpiredSubscriptions {

        @Test
        @DisplayName("expires_at 이 과거인 활성 구독은 비활성화된다")
        void expiredActiveSubscriptionIsDisabled() {
            final UUID subId = UUID.randomUUID();
            insertSubscription(subId, Instant.now().minus(1, ChronoUnit.DAYS), null);

            runMarkDisabledForExpired(OffsetDateTime.now());

            assertThat(isDisabled(subId)).isTrue();
        }

        @Test
        @DisplayName("expires_at 이 미래인 활성 구독은 비활성화되지 않는다")
        void notExpiredActiveSubscriptionIsNotDisabled() {
            final UUID subId = UUID.randomUUID();
            insertSubscription(subId, Instant.now().plus(30, ChronoUnit.DAYS), null);

            runMarkDisabledForExpired(OffsetDateTime.now());

            assertThat(isDisabled(subId)).isFalse();
        }

        @Test
        @DisplayName("expires_at 이 null 인 구독은 비활성화되지 않는다")
        void noExpirySubscriptionIsNotDisabled() {
            final UUID subId = UUID.randomUUID();
            insertSubscription(subId, null, null);

            runMarkDisabledForExpired(OffsetDateTime.now());

            assertThat(isDisabled(subId)).isFalse();
        }
    }

    @Nested
    @DisplayName("이미 비활성화된 구독")
    class AlreadyDisabledSubscriptions {

        @Test
        @DisplayName("이미 disabled_at 이 있는 구독은 cleanup 에서 갱신되지 않는다 (멱등)")
        void alreadyDisabledIsIdempotent() {
            final UUID subId = UUID.randomUUID();
            final Instant disabledTs = Instant.now().minus(1, ChronoUnit.HOURS);
            insertSubscription(
                    subId,
                    Instant.now().minus(1, ChronoUnit.DAYS),
                    disabledTs
            );

            runMarkDisabledForExpired(OffsetDateTime.now());

            // 이미 비활성화된 구독은 cleanup 대상에서 제외되므로 disabled_at 은 변경되지 않는다
            final Timestamp storedDisabledAt = jdbcTemplate.queryForObject(
                    "SELECT disabled_at FROM notification_push_subscriptions WHERE id = ?::uuid",
                    Timestamp.class, subId.toString());
            assertThat(storedDisabledAt).isNotNull();
            assertThat(storedDisabledAt.toInstant().truncatedTo(ChronoUnit.SECONDS))
                    .isEqualTo(disabledTs.truncatedTo(ChronoUnit.SECONDS));
        }
    }
}
