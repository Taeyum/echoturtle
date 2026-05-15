package kr.echoturtle.e2e.query;

import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * engagement schema {@code outbox_events} 테이블 직접 조회 helper.
 *
 * <p>E2E 시나리오에서 Kafka outbox 이벤트 발행 여부를 검증하기 위해 사용한다.
 * Awaitility 와 조합하여 이벤트가 발행될 때까지 polling 하는 패턴으로 활용한다.</p>
 *
 * <p>스키마 기준:
 * engagement-service {@code V001__init_schema.sql} + {@code V003__outbox_events_topic.sql}.
 * 컬럼: {@code id, aggregate_type, aggregate_id, event_type, topic, payload,
 * partition_key, created_at, published_at, version, traceparent, correlation_id}</p>
 *
 * @since 2026-05-15
 */
public class OutboxQuery {

    private static final String FIND_BY_TOPIC_AND_KEY_SQL = """
            SELECT id, aggregate_type, aggregate_id, event_type, topic,
                   payload, partition_key, created_at, published_at
              FROM engagement.outbox_events
             WHERE topic = ?
               AND partition_key = ?
             ORDER BY created_at DESC
             LIMIT ?
            """;

    private static final String FIND_PUBLISHED_BY_TOPIC_SQL = """
            SELECT id, aggregate_type, aggregate_id, event_type, topic,
                   payload, partition_key, created_at, published_at
              FROM engagement.outbox_events
             WHERE topic = ?
               AND published_at IS NOT NULL
             ORDER BY published_at DESC
             LIMIT ?
            """;

    private static final String COUNT_UNPUBLISHED_BY_TOPIC_SQL = """
            SELECT COUNT(*)
              FROM engagement.outbox_events
             WHERE topic = ?
               AND published_at IS NULL
            """;

    private static final String DELETE_BY_PARTITION_KEY_SQL =
            "DELETE FROM engagement.outbox_events WHERE partition_key = ?";

    private final JdbcTemplate jdbcTemplate;

    /**
     * engagement DB 에 연결된 {@link JdbcTemplate} 으로 OutboxQuery 를 생성한다.
     *
     * @param jdbcTemplate engagement schema 에 읽기 권한이 있는 JdbcTemplate
     * @since 2026-05-15
     */
    public OutboxQuery(final JdbcTemplate jdbcTemplate) {
        Objects.requireNonNull(jdbcTemplate, "jdbcTemplate must not be null");
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * topic 과 partition_key(aggregate_id) 로 outbox 이벤트를 조회한다.
     *
     * <p>결과가 없으면 빈 리스트를 반환한다.
     * 최신 순으로 최대 {@code limit} 건을 반환한다.</p>
     *
     * @param topic        Kafka topic 명 (예: {@code engagement.raid.lifecycle.v1})
     * @param partitionKey aggregate_id 겸 partition key (예: raidId UUID 문자열)
     * @param limit        최대 조회 건수
     * @return 조회된 row 목록 (없으면 빈 리스트)
     * @since 2026-05-15
     */
    public List<Map<String, Object>> findByTopicAndKey(
            final String topic,
            final String partitionKey,
            final int limit) {
        Objects.requireNonNull(topic, "topic must not be null");
        Objects.requireNonNull(partitionKey, "partitionKey must not be null");

        return this.jdbcTemplate.queryForList(FIND_BY_TOPIC_AND_KEY_SQL, topic, partitionKey, limit);
    }

    /**
     * topic 과 partition_key 로 가장 최근에 생성된 outbox 이벤트 한 건을 조회한다.
     *
     * @param topic        Kafka topic 명
     * @param partitionKey aggregate_id 겸 partition key
     * @return 가장 최근 이벤트 (없으면 empty)
     * @since 2026-05-15
     */
    public Optional<Map<String, Object>> findLatestByTopicAndKey(
            final String topic,
            final String partitionKey) {
        final List<Map<String, Object>> rows = findByTopicAndKey(topic, partitionKey, 1);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
    }

    /**
     * topic 에 해당하는 발행 완료({@code published_at IS NOT NULL}) outbox 이벤트를 조회한다.
     *
     * @param topic Kafka topic 명
     * @param limit 최대 조회 건수
     * @return 발행 완료된 이벤트 목록 (없으면 빈 리스트)
     * @since 2026-05-15
     */
    public List<Map<String, Object>> findPublishedByTopic(final String topic, final int limit) {
        Objects.requireNonNull(topic, "topic must not be null");

        return this.jdbcTemplate.queryForList(FIND_PUBLISHED_BY_TOPIC_SQL, topic, limit);
    }

    /**
     * topic 에 해당하는 미발행({@code published_at IS NULL}) outbox 이벤트 수를 반환한다.
     *
     * @param topic Kafka topic 명
     * @return 미발행 이벤트 수
     * @since 2026-05-15
     */
    public long countUnpublishedByTopic(final String topic) {
        Objects.requireNonNull(topic, "topic must not be null");

        final Long count = this.jdbcTemplate.queryForObject(
                COUNT_UNPUBLISHED_BY_TOPIC_SQL, Long.class, topic);
        return count != null ? count : 0L;
    }

    /**
     * partition_key 에 해당하는 모든 outbox 이벤트를 삭제한다.
     *
     * <p>E2E 시나리오 cleanup 에서 특정 레이드의 outbox row 를 정리할 때 사용한다.
     * engagement-service 의 Raid* 이벤트는 {@code partitionKey = raidId.toString()} 으로 발행되므로
     * raidId 문자열을 전달하면 해당 레이드의 모든 outbox row 를 삭제할 수 있다.</p>
     *
     * @param partitionKey 삭제 대상 partition_key (예: raidId UUID 문자열)
     * @since 2026-05-15
     */
    public void deleteByPartitionKey(final String partitionKey) {
        Objects.requireNonNull(partitionKey, "partitionKey must not be null");
        this.jdbcTemplate.update(DELETE_BY_PARTITION_KEY_SQL, partitionKey);
    }
}
