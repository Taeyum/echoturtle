package kr.echoturtle.monolithicapp.notification.infrastructure.persistence;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * 알림 토글 기본값 lazy insert 구현체.
 *
 * <p>PostgreSQL {@code ON CONFLICT (user_id) DO NOTHING}으로 race condition 없이 최초 1회만 삽입한다.</p>
 *
 * @since 2026-04-28
 */
@Repository
@RequiredArgsConstructor
public class NotificationPreferenceInsertRepositoryImpl implements NotificationPreferenceInsertRepository {

    private static final String INSERT_SQL =
            "INSERT INTO notification_preferences(user_id, created_at, updated_at) " +
            "VALUES (:userId, :now, :now) " +
            "ON CONFLICT (user_id) DO NOTHING";

    private final NamedParameterJdbcTemplate jdbcTemplate;

    /**
     * 해당 사용자의 알림 토글 기본값 row가 없는 경우에만 삽입한다.
     *
     * @param userId 사용자 ID
     * @param now    생성/수정 시각
     * @return 삽입된 행 수 (0 또는 1)
     * @since 2026-04-28
     */
    @Override
    public int insertDefaultIfAbsent(final UUID userId, final OffsetDateTime now) {
        final MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("userId", userId)
                .addValue("now", now);
        return this.jdbcTemplate.update(INSERT_SQL, params);
    }
}
