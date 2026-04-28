package kr.echoturtle.monolithicapp.notification.infrastructure.persistence;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import kr.echoturtle.monolithicapp.notification.domain.Notification;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

/**
 * 알림 native upsert 구현체.
 *
 * <p>PostgreSQL {@code ON CONFLICT DO NOTHING RETURNING id}를 사용하여 중복 삽입을 방어한다.
 * payload는 {@link ObjectMapper}로 JSON 직렬화 후 {@code CAST(:payload AS jsonb)}로 삽입한다.</p>
 *
 * @since 2026-04-28
 */
@Repository
@RequiredArgsConstructor
public class NotificationInsertRepositoryImpl implements NotificationInsertRepository {

    private static final String INSERT_SQL =
            "INSERT INTO notifications(id, user_id, type, title, body, link_url, payload, dedup_key, read_at, created_at) " +
            "VALUES (:id, :userId, :type, :title, :body, :linkUrl, CAST(:payload AS jsonb), :dedupKey, NULL, NOW()) " +
            "ON CONFLICT (user_id, dedup_key) WHERE dedup_key IS NOT NULL DO NOTHING " +
            "RETURNING id";

    private final NamedParameterJdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    /**
     * 알림을 삽입하고 생성된 ID를 반환한다.
     *
     * <p>dedup_key 충돌로 삽입이 무시된 경우 {@code Optional.empty()}를 반환한다.</p>
     *
     * @param notification 삽입할 알림 엔티티
     * @return 삽입된 알림 ID; 중복으로 무시된 경우 empty
     * @since 2026-04-28
     */
    @Override
    public Optional<UUID> insertOnConflictDoNothing(final Notification notification) {
        final String payloadJson = serializePayload(notification);
        final MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("id", notification.getId())
                .addValue("userId", notification.getUserId())
                .addValue("type", notification.getType().name())
                .addValue("title", notification.getTitle())
                .addValue("body", notification.getBody())
                .addValue("linkUrl", notification.getLinkUrl())
                .addValue("payload", payloadJson)
                .addValue("dedupKey", notification.getDedupKey());

        try {
            final UUID id = this.jdbcTemplate.queryForObject(INSERT_SQL, params, UUID.class);
            return Optional.ofNullable(id);
        } catch (final EmptyResultDataAccessException e) {
            return Optional.empty();
        }
    }

    private String serializePayload(final Notification notification) {
        try {
            return this.objectMapper.writeValueAsString(notification.getPayload());
        } catch (final JsonProcessingException e) {
            throw new IllegalStateException("알림 payload 직렬화에 실패했습니다", e);
        }
    }
}
