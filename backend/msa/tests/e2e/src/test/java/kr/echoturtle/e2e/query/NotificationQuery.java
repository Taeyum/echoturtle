package kr.echoturtle.e2e.query;

import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * user_core schema {@code notifications} 테이블 직접 조회 helper.
 *
 * <p>E2E 시나리오에서 알림 생성 여부를 검증하기 위해 사용한다.
 * Awaitility 와 조합하여 notification consumer 가 이벤트를 반영할 때까지 polling 한다.</p>
 *
 * <p>스키마 기준: user-service {@code V001__init_schema.sql}.
 * 컬럼: {@code id, recipient_id, notification_type, title, body,
 * action_url, is_read, created_at, updated_at}</p>
 *
 * <p><b>현재 알려진 제약</b>:
 * engagement publisher 의 {@code ce_type}({@code turtle.raid.completed.v1}) 과
 * user-service consumer 의 switch case({@code engagement.raid.completed.v1}) 사이에
 * prefix mismatch 가 있어 lifecycle 알림이 생성되지 않는다.
 * 이 결함이 수정될 때까지 notification 검증 시나리오는 {@code items=0} 을 허용한다.</p>
 *
 * @since 2026-05-15
 */
public class NotificationQuery {

    private static final String FIND_BY_RECIPIENT_AND_TYPE_SQL = """
            SELECT id, recipient_id, notification_type, title, body,
                   action_url, is_read, created_at
              FROM user_core.notifications
             WHERE recipient_id = ?::uuid
               AND notification_type = ?
             ORDER BY created_at DESC
             LIMIT ?
            """;

    private static final String FIND_BY_RECIPIENT_SQL = """
            SELECT id, recipient_id, notification_type, title, body,
                   action_url, is_read, created_at
              FROM user_core.notifications
             WHERE recipient_id = ?::uuid
             ORDER BY created_at DESC
             LIMIT ?
            """;

    private static final String COUNT_BY_RECIPIENT_AND_TYPE_SQL = """
            SELECT COUNT(*)
              FROM user_core.notifications
             WHERE recipient_id = ?::uuid
               AND notification_type = ?
            """;

    private static final String COUNT_BY_RECIPIENT_TYPE_AND_ACTION_URL_SQL = """
            SELECT COUNT(*)
              FROM user_core.notifications
             WHERE recipient_id = ?::uuid
               AND notification_type = ?
               AND action_url = ?
            """;

    private static final String COUNT_BY_RECIPIENT_TYPE_AND_RAID_ID_SQL = """
            SELECT COUNT(*)
              FROM user_core.notifications
             WHERE recipient_id = ?::uuid
               AND notification_type = ?
               AND action_url LIKE ?
            """;

    private static final String DELETE_BY_RECIPIENT_SQL =
            "DELETE FROM user_core.notifications WHERE recipient_id = ?::uuid";

    private static final String DELETE_BY_ACTION_URL_LIKE_SQL =
            "DELETE FROM user_core.notifications WHERE action_url LIKE ?";

    private final JdbcTemplate jdbcTemplate;

    /**
     * user DB 에 연결된 {@link JdbcTemplate} 으로 NotificationQuery 를 생성한다.
     *
     * <p>현재 notification 은 user-service PostgreSQL({@code user_core} schema) 에 저장된다.
     * user-service DB 에 연결된 JdbcTemplate 을 전달해야 한다.</p>
     *
     * @param jdbcTemplate user_core schema 에 읽기 권한이 있는 JdbcTemplate
     * @since 2026-05-15
     */
    public NotificationQuery(final JdbcTemplate jdbcTemplate) {
        Objects.requireNonNull(jdbcTemplate, "jdbcTemplate must not be null");
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * 수신자 userId 와 알림 유형으로 알림을 조회한다.
     *
     * <p>결과가 없으면 빈 리스트를 반환한다.
     * 최신 순으로 최대 {@code limit} 건을 반환한다.</p>
     *
     * @param recipientId      수신자 UUID
     * @param notificationType 알림 유형 (예: {@code RAID_COMPLETED}, {@code PHOTO_CONFIRMED})
     * @param limit            최대 조회 건수
     * @return 알림 row 목록 (없으면 빈 리스트)
     * @since 2026-05-15
     */
    public List<Map<String, Object>> findByRecipientAndType(
            final UUID recipientId,
            final String notificationType,
            final int limit) {
        Objects.requireNonNull(recipientId, "recipientId must not be null");
        Objects.requireNonNull(notificationType, "notificationType must not be null");

        return this.jdbcTemplate.queryForList(
                FIND_BY_RECIPIENT_AND_TYPE_SQL,
                recipientId.toString(), notificationType, limit);
    }

    /**
     * 수신자 userId 로 가장 최근 알림 한 건을 조회한다.
     *
     * @param recipientId      수신자 UUID
     * @param notificationType 알림 유형
     * @return 가장 최근 알림 (없으면 empty)
     * @since 2026-05-15
     */
    public Optional<Map<String, Object>> findLatestByRecipientAndType(
            final UUID recipientId,
            final String notificationType) {
        final List<Map<String, Object>> rows = findByRecipientAndType(recipientId, notificationType, 1);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
    }

    /**
     * 수신자 userId 로 전체 알림 목록을 조회한다.
     *
     * @param recipientId 수신자 UUID
     * @param limit       최대 조회 건수
     * @return 알림 목록 (없으면 빈 리스트)
     * @since 2026-05-15
     */
    public List<Map<String, Object>> findByRecipient(final UUID recipientId, final int limit) {
        Objects.requireNonNull(recipientId, "recipientId must not be null");

        return this.jdbcTemplate.queryForList(FIND_BY_RECIPIENT_SQL, recipientId.toString(), limit);
    }

    /**
     * 수신자 userId 와 알림 유형에 해당하는 알림 수를 반환한다.
     *
     * @param recipientId      수신자 UUID
     * @param notificationType 알림 유형
     * @return 알림 수
     * @since 2026-05-15
     */
    public long countByRecipientAndType(final UUID recipientId, final String notificationType) {
        Objects.requireNonNull(recipientId, "recipientId must not be null");
        Objects.requireNonNull(notificationType, "notificationType must not be null");

        final Long count = this.jdbcTemplate.queryForObject(
                COUNT_BY_RECIPIENT_AND_TYPE_SQL, Long.class,
                recipientId.toString(), notificationType);
        return count != null ? count : 0L;
    }

    /**
     * 수신자 userId, 알림 유형, action_url 이 정확히 일치하는 알림 수를 반환한다.
     *
     * <p>잔여 데이터의 false positive 를 차단하기 위해 검증 조건을 강화할 때 사용한다.</p>
     *
     * @param recipientId      수신자 UUID
     * @param notificationType 알림 유형 (예: {@code RAID_CANCELLED})
     * @param actionUrl        action_url 전체 값 (예: {@code /raids/{raidId}})
     * @return 일치하는 알림 수
     * @since 2026-05-15
     */
    public long countByRecipientTypeAndActionUrl(
            final UUID recipientId,
            final String notificationType,
            final String actionUrl) {
        Objects.requireNonNull(recipientId, "recipientId must not be null");
        Objects.requireNonNull(notificationType, "notificationType must not be null");
        Objects.requireNonNull(actionUrl, "actionUrl must not be null");

        final Long count = this.jdbcTemplate.queryForObject(
                COUNT_BY_RECIPIENT_TYPE_AND_ACTION_URL_SQL, Long.class,
                recipientId.toString(), notificationType, actionUrl);
        return count != null ? count : 0L;
    }

    /**
     * 수신자 userId, 알림 유형, raidId 기반 action_url LIKE 매칭으로 알림 수를 반환한다.
     *
     * <p>user-service 의 notification action_url 은 {@code /raids/{raidId}} 형식이므로
     * {@code action_url LIKE '%raidId%'} 로 특정 레이드의 알림만 필터링한다.
     * false positive 차단 목적으로 {@link #countByRecipientTypeAndActionUrl} 보다
     * 유연하게 사용할 수 있다.</p>
     *
     * @param recipientId      수신자 UUID
     * @param notificationType 알림 유형 (예: {@code RAID_CANCELLED})
     * @param raidId           레이드 UUID — {@code action_url LIKE '%raidId%'} 조건으로 사용
     * @return 일치하는 알림 수
     * @since 2026-05-15
     */
    public long countByRecipientTypeAndRaidId(
            final UUID recipientId,
            final String notificationType,
            final UUID raidId) {
        Objects.requireNonNull(recipientId, "recipientId must not be null");
        Objects.requireNonNull(notificationType, "notificationType must not be null");
        Objects.requireNonNull(raidId, "raidId must not be null");

        final Long count = this.jdbcTemplate.queryForObject(
                COUNT_BY_RECIPIENT_TYPE_AND_RAID_ID_SQL, Long.class,
                recipientId.toString(), notificationType, "%" + raidId + "%");
        return count != null ? count : 0L;
    }

    /**
     * 수신자 userId 에 해당하는 모든 알림을 삭제한다.
     *
     * <p>E2E 시나리오 cleanup 에서 특정 사용자의 알림 전체를 정리할 때 사용한다.</p>
     *
     * @param recipientId 수신자 UUID
     * @since 2026-05-15
     */
    public void deleteByRecipient(final UUID recipientId) {
        Objects.requireNonNull(recipientId, "recipientId must not be null");
        this.jdbcTemplate.update(DELETE_BY_RECIPIENT_SQL, recipientId.toString());
    }

    /**
     * raidId 기반 action_url LIKE 매칭으로 해당 레이드의 알림을 모두 삭제한다.
     *
     * <p>{@code action_url LIKE '%raidId%'} 조건으로 삭제한다.
     * user-service action_url 패턴({@code /raids/{raidId}}) 에 기반하며,
     * E2E 시나리오 cleanup 시 레이드 단위로 알림을 정리할 때 사용한다.</p>
     *
     * @param raidId 삭제 대상 레이드 UUID
     * @since 2026-05-15
     */
    public void deleteByRaidId(final UUID raidId) {
        Objects.requireNonNull(raidId, "raidId must not be null");
        this.jdbcTemplate.update(DELETE_BY_ACTION_URL_LIKE_SQL, "%" + raidId + "%");
    }
}
