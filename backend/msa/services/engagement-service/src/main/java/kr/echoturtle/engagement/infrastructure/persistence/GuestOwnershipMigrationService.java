package kr.echoturtle.engagement.infrastructure.persistence;

import kr.echoturtle.engagement.domain.ProcessedEventId;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * 게스트 활동 소유권 마이그레이션 서비스.
 *
 * <p>{@code user.guest.claimed.v1} 이벤트 수신 시 engagement 스키마 내
 * {@code guestUserId} 를 참조하는 모든 테이블의 {@code user_id} 컬럼을 {@code userId} 로 갱신한다.</p>
 *
 * <p><b>UNIQUE 제약 충돌 처리</b>:
 * {@code engagement_participation} 의 UNIQUE(raid_id, user_id) 와
 * {@code user_badges} 의 UNIQUE(user_id, badge_id) 제약으로 인해
 * 동일 레이드/뱃지에 이미 {@code userId} 행이 존재하면 UPDATE 가 충돌한다.
 * 이 경우 {@code guestUserId} 행을 DELETE 하여 registered user 의 데이터를 보존한다.</p>
 *
 * <p><b>멱등성</b>: {@link ProcessedEventId} PK INSERT 로 중복 이벤트를 원자적으로 차단한다.
 * 동일 이벤트 재전달 시 {@link DataIntegrityViolationException} 이 발생하고
 * consumer 는 silent skip 처리한다.</p>
 *
 * <p><b>트랜잭션 원자성</b>: 모든 UPDATE / DELETE + {@code processed_event_id} INSERT 는
 * 단일 트랜잭션 안에서 수행된다. 부분 실패가 발생하면 전체 롤백 후 Kafka 재전달을 통해 재처리한다.</p>
 *
 * @since 2026-05-19
 */
@Slf4j
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class GuestOwnershipMigrationService {

    private final JdbcTemplate jdbcTemplate;
    private final ProcessedEventIdRepository processedEventIdRepository;

    /**
     * 게스트 사용자의 모든 engagement 활동 소유권을 등록 사용자로 이전한다.
     *
     * <p>멱등성 INSERT 가 성공한 경우에만 마이그레이션을 수행한다.
     * PK 충돌 시 {@link DataIntegrityViolationException} 이 발생하여 caller 가 silent skip 처리한다.</p>
     *
     * <p>마이그레이션 대상 테이블:
     * <ul>
     *   <li>{@code engagement_participation} — UNIQUE(raid_id, user_id) 충돌 시 guest 행 DELETE</li>
     *   <li>{@code turtle_stats} — PK(user_id) 이므로 UPDATE 불가; guest 행 DELETE 후 registered 행이 보존됨</li>
     *   <li>{@code user_badges} — UNIQUE(user_id, badge_id) 충돌 시 guest 행 DELETE</li>
     *   <li>{@code engagement_cumulative_ranking_snapshot} — 복합 PK(snapshot_date, user_id) 충돌 시 guest 행 DELETE</li>
     * </ul>
     * </p>
     *
     * @param eventId     CloudEvents 봉투 id (멱등성 키)
     * @param userId      자격을 흡수한 등록 사용자 ID (신규 소유자)
     * @param guestUserId 흡수된 게스트 사용자 ID (이전 소유자)
     * @param processedAt 처리 완료 일시
     * @throws DataIntegrityViolationException 동일 eventId 가 이미 처리된 경우 (멱등성 차단)
     * @since 2026-05-19
     */
    @Transactional
    public void migrate(
            final UUID eventId,
            final UUID userId,
            final UUID guestUserId,
            final OffsetDateTime processedAt) {

        // ─── 멱등성 INSERT (PK 충돌 시 DataIntegrityViolationException → caller skip) ──────
        this.processedEventIdRepository.save(ProcessedEventId.of(eventId, processedAt));
        this.processedEventIdRepository.flush();

        // ─── engagement_participation ────────────────────────────────────────────────────
        // 동일 raid_id에 이미 userId 행이 존재하면 guest 행 DELETE, 없으면 UPDATE
        this.migrateParticipation(userId, guestUserId);

        // ─── turtle_stats ────────────────────────────────────────────────────────────────
        // PK가 user_id이므로 UPDATE 불가 — userId 행이 이미 존재하면 guest 행 DELETE만
        // userId 행이 없는 경우 guest 행을 그대로 유지 (stats 보존)
        this.migrateTurtleStats(userId, guestUserId);

        // ─── user_badges ─────────────────────────────────────────────────────────────────
        // 동일 badge_id에 이미 userId 행이 존재하면 guest 행 DELETE, 없으면 UPDATE
        this.migrateUserBadges(userId, guestUserId);

        // ─── engagement_cumulative_ranking_snapshot ──────────────────────────────────────
        // 복합 PK(snapshot_date, user_id) — 동일 snapshot_date에 userId 행 존재 시 guest 행 DELETE
        this.migrateCumulativeRankingSnapshot(userId, guestUserId);

        log.info("게스트 소유권 마이그레이션 완료: eventId={}, userId={}, guestUserId={}",
                eventId, userId, guestUserId);
    }

    /**
     * engagement_participation 테이블의 소유권을 이전한다.
     *
     * <p>등록 사용자가 이미 동일 레이드에 참여 중이면 게스트 행을 삭제하고,
     * 그렇지 않으면 user_id 를 갱신한다.</p>
     *
     * @param userId      신규 소유자 ID
     * @param guestUserId 이전 소유자 ID
     * @since 2026-05-19
     */
    private void migrateParticipation(final UUID userId, final UUID guestUserId) {
        // 충돌 가능한 guest 행 — 같은 raid_id에 userId 행이 이미 존재하는 경우
        final int conflictDeleted = this.jdbcTemplate.update("""
                DELETE FROM engagement.engagement_participation
                WHERE user_id = ?
                  AND raid_id IN (
                      SELECT raid_id
                      FROM engagement.engagement_participation
                      WHERE user_id = ?
                  )
                """, guestUserId, userId);

        // 충돌 없는 나머지 guest 행은 userId 로 UPDATE
        final int updated = this.jdbcTemplate.update("""
                UPDATE engagement.engagement_participation
                SET user_id = ?
                WHERE user_id = ?
                """, userId, guestUserId);

        log.debug("engagement_participation 마이그레이션: userId={}, guestUserId={}, conflictDeleted={}, updated={}",
                userId, guestUserId, conflictDeleted, updated);
    }

    /**
     * turtle_stats 테이블의 소유권을 이전한다.
     *
     * <p>PK 가 user_id 이므로 registered user 의 stats 행이 이미 존재하면
     * guest 행을 삭제한다. registered user 의 stats 행이 없으면 guest 행을 그대로 보존한다.
     * stats 직접 이전(UPDATE)은 복합 통계 의미론(레벨/경험치/포인트) 왜곡 위험이 있어 수행하지 않는다.</p>
     *
     * @param userId      신규 소유자 ID
     * @param guestUserId 이전 소유자 ID
     * @since 2026-05-19
     */
    private void migrateTurtleStats(final UUID userId, final UUID guestUserId) {
        // registered user 의 stats 행이 존재하면 guest 행 DELETE
        final int deleted = this.jdbcTemplate.update("""
                DELETE FROM engagement.turtle_stats
                WHERE user_id = ?
                  AND EXISTS (
                      SELECT 1 FROM engagement.turtle_stats WHERE user_id = ?
                  )
                """, guestUserId, userId);

        log.debug("turtle_stats 마이그레이션: userId={}, guestUserId={}, deleted={}",
                userId, guestUserId, deleted);
    }

    /**
     * user_badges 테이블의 소유권을 이전한다.
     *
     * <p>등록 사용자가 이미 동일 badge_id 를 보유하면 게스트 행을 삭제하고,
     * 그렇지 않으면 user_id 를 갱신한다.</p>
     *
     * @param userId      신규 소유자 ID
     * @param guestUserId 이전 소유자 ID
     * @since 2026-05-19
     */
    private void migrateUserBadges(final UUID userId, final UUID guestUserId) {
        // 충돌 가능한 guest 행 삭제
        final int conflictDeleted = this.jdbcTemplate.update("""
                DELETE FROM engagement.user_badges
                WHERE user_id = ?
                  AND badge_id IN (
                      SELECT badge_id
                      FROM engagement.user_badges
                      WHERE user_id = ?
                  )
                """, guestUserId, userId);

        // 나머지 guest 행 UPDATE
        final int updated = this.jdbcTemplate.update("""
                UPDATE engagement.user_badges
                SET user_id = ?
                WHERE user_id = ?
                """, userId, guestUserId);

        log.debug("user_badges 마이그레이션: userId={}, guestUserId={}, conflictDeleted={}, updated={}",
                userId, guestUserId, conflictDeleted, updated);
    }

    /**
     * engagement_cumulative_ranking_snapshot 테이블의 소유권을 이전한다.
     *
     * <p>복합 PK(snapshot_date, user_id) — 등록 사용자가 이미 동일 snapshot_date 에 존재하면
     * 게스트 행을 삭제하고, 그렇지 않으면 user_id 를 갱신한다.</p>
     *
     * @param userId      신규 소유자 ID
     * @param guestUserId 이전 소유자 ID
     * @since 2026-05-19
     */
    private void migrateCumulativeRankingSnapshot(final UUID userId, final UUID guestUserId) {
        // 충돌 가능한 guest 행 삭제
        final int conflictDeleted = this.jdbcTemplate.update("""
                DELETE FROM engagement.engagement_cumulative_ranking_snapshot
                WHERE user_id = ?
                  AND snapshot_date IN (
                      SELECT snapshot_date
                      FROM engagement.engagement_cumulative_ranking_snapshot
                      WHERE user_id = ?
                  )
                """, guestUserId, userId);

        // 나머지 guest 행 UPDATE
        final int updated = this.jdbcTemplate.update("""
                UPDATE engagement.engagement_cumulative_ranking_snapshot
                SET user_id = ?
                WHERE user_id = ?
                """, userId, guestUserId);

        log.debug("cumulative_ranking_snapshot 마이그레이션: userId={}, guestUserId={}, conflictDeleted={}, updated={}",
                userId, guestUserId, conflictDeleted, updated);
    }
}
