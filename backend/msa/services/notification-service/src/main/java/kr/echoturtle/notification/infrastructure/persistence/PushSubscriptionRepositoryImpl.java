package kr.echoturtle.notification.infrastructure.persistence;

import kr.echoturtle.notification.domain.PushSubscription;
import kr.echoturtle.notification.domain.PushSubscriptionRepository;
import kr.echoturtle.notification.domain.UpsertOutcome;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Types;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Push 구독 영속화 port 구현체.
 *
 * <p>native upsert 는 PostgreSQL {@code INSERT ... ON CONFLICT (endpoint) DO UPDATE ... RETURNING id, (xmax = 0) AS inserted}
 * 를 사용하여 race-free 를 보장한다. {@code xmax = 0} 이면 신규 삽입, 그렇지 않으면 갱신이다.</p>
 *
 * <p>단순 조회 / 일괄 비활성화는 {@link PushSubscriptionJpaRepository} 에 위임한다.</p>
 *
 * @since 2026-05-17
 */
@Repository
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class PushSubscriptionRepositoryImpl implements PushSubscriptionRepository {

    private static final String UPSERT_SQL = """
            INSERT INTO notification_core.notification_push_subscriptions
                (id, user_id, endpoint, p256dh, auth, expires_at,
                 failure_count, last_failed_at, disabled_at, version, created_at, updated_at)
            VALUES
                (:id, :userId, :endpoint, :p256dh, :auth, :expiresAt,
                 0, NULL, NULL, 0, :now, :now)
            ON CONFLICT (endpoint) DO UPDATE SET
                p256dh         = EXCLUDED.p256dh,
                auth           = EXCLUDED.auth,
                expires_at     = EXCLUDED.expires_at,
                failure_count  = 0,
                last_failed_at = NULL,
                disabled_at    = NULL,
                version        = notification_push_subscriptions.version + 1,
                updated_at     = EXCLUDED.updated_at
            RETURNING id, (xmax = 0) AS inserted
            """;

    private final NamedParameterJdbcTemplate jdbcTemplate;
    private final PushSubscriptionJpaRepository jpaRepository;

    /**
     * endpoint 기준 native upsert 를 수행하고 결과를 반환한다.
     *
     * <p>RETURNING 절의 {@code xmax = 0} 컬럼으로 신규 삽입({@link UpsertOutcome.Inserted})과
     * 갱신({@link UpsertOutcome.Updated})을 구분한다.</p>
     *
     * @param id        신규 삽입 시 사용할 ID
     * @param userId    구독 소유 사용자 ID
     * @param endpoint  브라우저 Push service endpoint URL
     * @param p256dh    구독 공개 키 (base64url)
     * @param auth      구독 인증 시크릿 (base64url)
     * @param expiresAt 만료 시각; null 허용
     * @param now       upsert 기준 시각
     * @return {@link UpsertOutcome.Inserted} 또는 {@link UpsertOutcome.Updated}
     * @since 2026-05-17
     */
    @Override
    @Transactional
    public UpsertOutcome upsertByEndpoint(
            final UUID id,
            final UUID userId,
            final String endpoint,
            final String p256dh,
            final String auth,
            final OffsetDateTime expiresAt,
            final OffsetDateTime now) {
        Objects.requireNonNull(id, "id must not be null");
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(endpoint, "endpoint must not be null");
        Objects.requireNonNull(p256dh, "p256dh must not be null");
        Objects.requireNonNull(auth, "auth must not be null");
        Objects.requireNonNull(now, "now must not be null");

        final MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("id", id)
                .addValue("userId", userId)
                .addValue("endpoint", endpoint)
                .addValue("p256dh", p256dh)
                .addValue("auth", auth)
                .addValue("expiresAt", expiresAt, Types.TIMESTAMP_WITH_TIMEZONE)
                .addValue("now", now, Types.TIMESTAMP_WITH_TIMEZONE);

        return this.jdbcTemplate.queryForObject(UPSERT_SQL, params, (rs, rowNum) -> {
            final UUID resultId = UUID.fromString(rs.getString("id"));
            final boolean inserted = rs.getBoolean("inserted");
            return inserted
                    ? new UpsertOutcome.Inserted(resultId)
                    : new UpsertOutcome.Updated(resultId);
        });
    }

    /**
     * 구독 ID 로 구독을 조회한다 (활성/비활성 포함).
     *
     * @param id 조회할 구독 UUID
     * @return 구독; 미존재 시 empty
     * @since 2026-05-17
     */
    @Override
    public Optional<PushSubscription> findById(final UUID id) {
        Objects.requireNonNull(id, "id must not be null");
        return this.jpaRepository.findById(id);
    }

    /**
     * endpoint 로 활성 구독을 조회한다.
     *
     * @param endpoint 조회할 endpoint URL
     * @return 활성 구독; 미존재 또는 비활성 시 empty
     * @since 2026-05-17
     */
    @Override
    public Optional<PushSubscription> findActiveByEndpoint(final String endpoint) {
        Objects.requireNonNull(endpoint, "endpoint must not be null");
        return this.jpaRepository.findActiveByEndpoint(endpoint);
    }

    /**
     * 사용자의 활성 구독 목록을 조회한다.
     *
     * @param userId 사용자 ID
     * @return 활성 구독 목록; 없으면 빈 리스트
     * @since 2026-05-17
     */
    @Override
    public List<PushSubscription> findActiveByUserId(final UUID userId) {
        Objects.requireNonNull(userId, "userId must not be null");
        return this.jpaRepository.findActiveByUserId(userId);
    }

    /**
     * 사용자의 모든 활성 구독을 일괄 소프트 삭제한다.
     *
     * @param userId 소유 사용자 ID
     * @param now    비활성화 기준 시각
     * @return 변경된 row 수
     * @since 2026-05-17
     */
    @Override
    @Transactional
    public int disableAllActiveByUserId(final UUID userId, final OffsetDateTime now) {
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(now, "now must not be null");
        return this.jpaRepository.disableAllActiveByUserId(userId, now);
    }
}
