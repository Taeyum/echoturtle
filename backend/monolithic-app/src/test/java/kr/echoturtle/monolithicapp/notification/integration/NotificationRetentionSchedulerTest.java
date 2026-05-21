package kr.echoturtle.monolithicapp.notification.integration;

import io.micrometer.core.instrument.MeterRegistry;
import kr.echoturtle.monolithicapp._support.AbstractIntegrationTest;
import kr.echoturtle.monolithicapp.notification.infrastructure.scheduler.NotificationRetentionScheduler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 만료 알림 자동 정리 스케줄러 통합 테스트.
 *
 * <p>90일/365일 경계 row를 직접 삽입하고 {@link NotificationRetentionScheduler#runOnce()}를 호출하여
 * 보존 대상과 삭제 대상이 올바르게 분류되는지 검증한다.</p>
 *
 * @since 2026-04-28
 */
class NotificationRetentionSchedulerTest extends AbstractIntegrationTest {

    @Autowired
    private NotificationRetentionScheduler scheduler;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private MeterRegistry meterRegistry;

    private UUID userId;

    @BeforeEach
    void setUp() {
        this.userId = UUID.randomUUID();
        insertUser(this.userId);
    }

    @AfterEach
    void tearDown() {
        this.jdbcTemplate.update("DELETE FROM notifications WHERE user_id = ?", this.userId);
        this.jdbcTemplate.update("DELETE FROM users WHERE id = ?", this.userId);
    }

    @Nested
    @DisplayName("90일 경계 — 읽음 처리된 알림")
    class ReadAtBoundary {

        @Test
        @DisplayName("read_at이 91일 전인 알림은 삭제된다")
        void read_at_91일_전_알림은_삭제된다() {
            // Given
            final UUID deletedId = insertNotification(userId, 91);

            // When
            scheduler.runOnce();

            // Then
            final int count = countNotification(deletedId);
            assertThat(count).as("91일 전 읽음 알림은 삭제되어야 한다").isZero();
        }

        @Test
        @DisplayName("read_at이 89일 전인 알림은 보존된다")
        void read_at_89일_전_알림은_보존된다() {
            // Given
            final UUID preservedId = insertNotification(userId, 89);

            // When
            scheduler.runOnce();

            // Then
            final int count = countNotification(preservedId);
            assertThat(count).as("89일 전 읽음 알림은 보존되어야 한다").isOne();
        }
    }

    @Nested
    @DisplayName("365일 경계 — 읽지 않은 알림")
    class UnreadBoundary {

        @Test
        @DisplayName("created_at이 366일 전이고 read_at이 NULL인 알림은 삭제된다")
        void created_at_366일_전_미읽음_알림은_삭제된다() {
            // Given
            final UUID deletedId = insertUnreadNotification(userId, 366);

            // When
            scheduler.runOnce();

            // Then
            final int count = countNotification(deletedId);
            assertThat(count).as("366일 전 미읽음 알림은 삭제되어야 한다").isZero();
        }

        @Test
        @DisplayName("created_at이 364일 전이고 read_at이 NULL인 알림은 보존된다")
        void created_at_364일_전_미읽음_알림은_보존된다() {
            // Given
            final UUID preservedId = insertUnreadNotification(userId, 364);

            // When
            scheduler.runOnce();

            // Then
            final int count = countNotification(preservedId);
            assertThat(count).as("364일 전 미읽음 알림은 보존되어야 한다").isOne();
        }
    }

    @Nested
    @DisplayName("메트릭 카운터")
    class MetricCounter {

        @Test
        @DisplayName("삭제된 row 수만큼 메트릭 카운터가 증가한다")
        void 삭제된_row_수만큼_메트릭_카운터가_증가한다() {
            // Given
            final double before = getDeletedCounter();
            insertNotification(userId, 91);
            insertUnreadNotification(userId, 366);

            // When
            scheduler.runOnce();

            // Then
            final double after = getDeletedCounter();
            assertThat(after - before)
                    .as("삭제된 2건만큼 카운터가 증가해야 한다")
                    .isEqualTo(2.0);
        }

        @Test
        @DisplayName("삭제 대상이 없으면 메트릭 카운터가 변하지 않는다")
        void 삭제_대상_없으면_메트릭_카운터_변동_없다() {
            // Given
            final double before = getDeletedCounter();
            insertNotification(userId, 89);

            // When
            scheduler.runOnce();

            // Then
            final double after = getDeletedCounter();
            assertThat(after - before)
                    .as("보존 대상만 있으면 카운터 변동이 없어야 한다")
                    .isZero();
        }
    }

    // ===== private helpers =====

    private void insertUser(final UUID id) {
        this.jdbcTemplate.update("""
                INSERT INTO users (id, account_state, role, email, nickname, promoted_at, last_active_at, created_at, updated_at)
                VALUES (?::uuid, 'REGISTERED', 'USER', ?::text, ?::text, NOW(), NOW(), NOW(), NOW())
                """,
                id.toString(),
                "retention-test-" + id + "@test.local",
                "보존테스트-" + id);
    }

    /**
     * read_at이 있는 알림을 삽입한다.
     *
     * @param uid            수신자 사용자 ID
     * @param daysAgoReadAt  read_at을 몇 일 전으로 설정할지 (양수)
     * @return 삽입된 알림 ID
     */
    private UUID insertNotification(final UUID uid, final int daysAgoReadAt) {
        final UUID id = UUID.randomUUID();
        this.jdbcTemplate.update(
                "INSERT INTO notifications (id, user_id, type, title, body, payload, read_at, created_at) "
                        + "VALUES (?::uuid, ?::uuid, 'RAID_END', '제목', '본문', '{\"v\":1}'::jsonb, "
                        + "NOW() - (? || ' days')::INTERVAL, NOW() - (? || ' days')::INTERVAL)",
                id.toString(), uid.toString(), daysAgoReadAt, daysAgoReadAt + 1);
        return id;
    }

    /**
     * read_at이 NULL인 알림을 삽입한다.
     *
     * @param uid               수신자 사용자 ID
     * @param daysAgoCreatedAt  created_at을 몇 일 전으로 설정할지 (양수)
     * @return 삽입된 알림 ID
     */
    private UUID insertUnreadNotification(final UUID uid, final int daysAgoCreatedAt) {
        final UUID id = UUID.randomUUID();
        this.jdbcTemplate.update(
                "INSERT INTO notifications (id, user_id, type, title, body, payload, created_at) "
                        + "VALUES (?::uuid, ?::uuid, 'RAID_END', '제목', '본문', '{\"v\":1}'::jsonb, "
                        + "NOW() - (? || ' days')::INTERVAL)",
                id.toString(), uid.toString(), daysAgoCreatedAt);
        return id;
    }

    private int countNotification(final UUID notificationId) {
        final Integer count = this.jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM notifications WHERE id = ?::uuid",
                Integer.class,
                notificationId.toString());
        return count == null ? 0 : count;
    }

    private double getDeletedCounter() {
        final io.micrometer.core.instrument.Counter counter =
                meterRegistry.find("notifications.retention.deleted").counter();
        return counter == null ? 0.0 : counter.count();
    }
}
