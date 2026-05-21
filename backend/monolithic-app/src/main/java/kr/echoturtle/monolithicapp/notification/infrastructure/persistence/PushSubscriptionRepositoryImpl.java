package kr.echoturtle.monolithicapp.notification.infrastructure.persistence;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Types;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * 푸시 구독 native upsert 구현체.
 *
 * <p>PostgreSQL {@code INSERT ... ON CONFLICT (endpoint) DO UPDATE ... RETURNING id} 를 사용하여
 * race-free upsert 를 보장한다.
 * {@link NamedParameterJdbcTemplate} 과 {@link MapSqlParameterSource} 를 사용하여
 * {@code TIMESTAMPTZ} 컬럼에 명시적 SQL 타입을 지정한다.</p>
 *
 * @since 2026-05-07
 */
@Repository
@RequiredArgsConstructor
public class PushSubscriptionRepositoryImpl implements PushSubscriptionRepository {

    private static final String UPSERT_SQL = """
            INSERT INTO notification_push_subscriptions
                (id, user_id, endpoint, p256dh, auth, expires_at,
                 failure_count, last_failed_at, disabled_at, version, created_at, updated_at)
            VALUES (:id, :userId, :endpoint, :p256dh, :auth, :expiresAt,
                    0, NULL, NULL, 0, :now, :now)
            ON CONFLICT (endpoint) DO UPDATE SET
                user_id        = EXCLUDED.user_id,
                p256dh         = EXCLUDED.p256dh,
                auth           = EXCLUDED.auth,
                expires_at     = EXCLUDED.expires_at,
                failure_count  = 0,
                last_failed_at = NULL,
                disabled_at    = NULL,
                version        = notification_push_subscriptions.version + 1,
                updated_at     = EXCLUDED.updated_at
            RETURNING id
            """;

    private final NamedParameterJdbcTemplate jdbcTemplate;

    /**
     * endpoint 기준 native upsert 를 수행하고 저장된 row 의 id 를 반환한다.
     *
     * <p>신규 삽입과 conflict update 양쪽 모두 {@code RETURNING id} 를 통해 id 를 반환하므로
     * {@code EmptyResultDataAccessException} 처리가 필요 없다.</p>
     *
     * @param id        신규 삽입 시 사용할 ID
     * @param userId    구독 소유 사용자 ID
     * @param endpoint  브라우저 Push service endpoint URL
     * @param p256dh    구독 공개 키 (base64url)
     * @param auth      구독 인증 시크릿 (base64url)
     * @param expiresAt 만료 시각; null 허용
     * @param now       upsert 기준 시각
     * @return 저장된 row 의 id
     * @since 2026-05-07
     */
    @Override
    public UUID upsertByEndpoint(
            final UUID id,
            final UUID userId,
            final String endpoint,
            final String p256dh,
            final String auth,
            final OffsetDateTime expiresAt,
            final OffsetDateTime now) {
        final MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("id", id)
                .addValue("userId", userId)
                .addValue("endpoint", endpoint)
                .addValue("p256dh", p256dh)
                .addValue("auth", auth)
                .addValue("expiresAt", expiresAt, Types.TIMESTAMP_WITH_TIMEZONE)
                .addValue("now", now, Types.TIMESTAMP_WITH_TIMEZONE);

        return this.jdbcTemplate.queryForObject(UPSERT_SQL, params, UUID.class);
    }
}
