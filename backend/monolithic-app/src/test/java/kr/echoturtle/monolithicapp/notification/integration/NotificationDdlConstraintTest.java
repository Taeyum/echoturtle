package kr.echoturtle.monolithicapp.notification.integration;

import kr.echoturtle.monolithicapp._support.AbstractIntegrationTest;
import kr.echoturtle.monolithicapp.notification.integration._support.NotificationContractTestFixtures;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.OffsetDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 알림 DDL 제약 조건 회귀를 검증한다.
 */
class NotificationDdlConstraintTest extends AbstractIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private NotificationContractTestFixtures fixtures;

    @Nested
    class Payload_v_constraint {

        @Test
        void insert_withoutPayloadV_violates23514() {
            final UUID userId = fixtures.createRegisteredUser();
            final UUID notificationId = UUID.randomUUID();

            assertThatThrownBy(() ->
                    jdbcTemplate.update(
                            """
                            INSERT INTO notifications(id, user_id, type, title, body, payload, created_at)
                            VALUES (?, ?, 'RAID_END', '테스트', '본문', CAST('{"raidId":"test"}' AS jsonb), ?)
                            """,
                            notificationId,
                            userId,
                            OffsetDateTime.now()
                    )
            ).hasMessageContaining("notifications_payload_v_present");
        }

        @Test
        void insert_withPayloadV_succeeds() {
            final UUID userId = fixtures.createRegisteredUser();
            final UUID notificationId = UUID.randomUUID();

            jdbcTemplate.update(
                    """
                    INSERT INTO notifications(id, user_id, type, title, body, payload, created_at)
                    VALUES (?, ?, 'RAID_END', '테스트', '본문', CAST('{"v":1,"raidId":"test"}' AS jsonb), ?)
                    """,
                    notificationId,
                    userId,
                    OffsetDateTime.now()
            );

            final Integer count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM notifications WHERE id = ?",
                    Integer.class,
                    notificationId
            );
            assertThat(count).isEqualTo(1);
        }
    }

    @Nested
    class Dedup_key_unique_constraint {

        @Test
        void insert_duplicateDedupKey_violates23505() {
            final UUID userId = fixtures.createRegisteredUser();
            final String dedupKey = "RAID_END:test-dedup-" + UUID.randomUUID();

            jdbcTemplate.update(
                    """
                    INSERT INTO notifications(id, user_id, type, title, body, payload, dedup_key, created_at)
                    VALUES (?, ?, 'RAID_END', '테스트', '본문', CAST('{"v":1}' AS jsonb), ?, ?)
                    """,
                    UUID.randomUUID(),
                    userId,
                    dedupKey,
                    OffsetDateTime.now()
            );

            assertThatThrownBy(() ->
                    jdbcTemplate.update(
                            """
                            INSERT INTO notifications(id, user_id, type, title, body, payload, dedup_key, created_at)
                            VALUES (?, ?, 'RAID_END', '테스트2', '본문2', CAST('{"v":1}' AS jsonb), ?, ?)
                            """,
                            UUID.randomUUID(),
                            userId,
                            dedupKey,
                            OffsetDateTime.now()
                    )
            ).hasMessageContaining("notifications_user_dedup_key_uq");
        }

        @Test
        void insert_nullDedupKey_allowsDuplicate() {
            final UUID userId = fixtures.createRegisteredUser();

            jdbcTemplate.update(
                    """
                    INSERT INTO notifications(id, user_id, type, title, body, payload, dedup_key, created_at)
                    VALUES (?, ?, 'RAID_END', '테스트', '본문', CAST('{"v":1}' AS jsonb), NULL, ?)
                    """,
                    UUID.randomUUID(),
                    userId,
                    OffsetDateTime.now()
            );

            jdbcTemplate.update(
                    """
                    INSERT INTO notifications(id, user_id, type, title, body, payload, dedup_key, created_at)
                    VALUES (?, ?, 'RAID_END', '테스트2', '본문2', CAST('{"v":1}' AS jsonb), NULL, ?)
                    """,
                    UUID.randomUUID(),
                    userId,
                    OffsetDateTime.now()
            );

            final Integer count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM notifications WHERE user_id = ? AND dedup_key IS NULL",
                    Integer.class,
                    userId
            );
            assertThat(count).isEqualTo(2);
        }
    }

    @Nested
    class Cursor_index_column_order {

        @Test
        void cursorIndex_existsOnNotificationsTable() {
            final Integer count = jdbcTemplate.queryForObject(
                    """
                    SELECT COUNT(*) FROM pg_indexes
                    WHERE tablename = 'notifications'
                      AND indexname = 'notifications_user_cursor_idx'
                    """,
                    Integer.class
            );

            assertThat(count).isEqualTo(1);
        }

        @Test
        void dedupUniqueIndex_isPartialIndexOnNonNullDedupKey() {
            final String indexDef = jdbcTemplate.queryForObject(
                    """
                    SELECT indexdef FROM pg_indexes
                    WHERE tablename = 'notifications'
                      AND indexname = 'notifications_user_dedup_key_uq'
                    """,
                    String.class
            );

            assertThat(indexDef)
                    .as("partial unique 인덱스는 dedup_key IS NOT NULL 조건을 포함해야 한다")
                    .containsIgnoringCase("where")
                    .containsIgnoringCase("dedup_key");
        }
    }
}
