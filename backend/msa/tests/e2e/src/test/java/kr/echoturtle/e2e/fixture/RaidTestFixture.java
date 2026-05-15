package kr.echoturtle.e2e.fixture;

import org.springframework.jdbc.core.JdbcTemplate;

import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Objects;
import java.util.UUID;

/**
 * engagement DB 에 테스트 레이드를 직접 INSERT 하는 fixture helper.
 *
 * <p>운영 코드를 변경하지 않고 원하는 상태의 레이드를 E2E 시나리오 시작 전에
 * 데이터베이스 수준에서 직접 생성한다.
 * 스키마 기준은 engagement-service {@code db/migration/V001__init_schema.sql} 이다.</p>
 *
 * <p><b>트랜잭션</b>: JdbcTemplate 의 기본 auto-commit 모드를 사용한다.
 * 테스트 격리가 필요한 경우 호출 측이 {@code TransactionTemplate} 으로 감싸거나
 * 시나리오 종료 후 {@link #deleteRaid(UUID)} 로 정리한다.</p>
 *
 * @since 2026-05-15
 */
public class RaidTestFixture {

    /**
     * engagement.raids 테이블에 레이드를 삽입하는 SQL.
     * V001__init_schema.sql 의 컬럼 정의와 1:1 정합한다.
     */
    private static final String INSERT_RAID_SQL = """
            INSERT INTO engagement.raids (
                id, raid_type, creator_id, status, title, description,
                location_name, location_lat, location_lng, capacity,
                scheduled_at, start_at, end_at, cancelled_at,
                active_qr_token_hash, active_qr_issued_at, active_qr_expires_at,
                created_at, updated_at
            ) VALUES (
                ?::uuid, ?, ?::uuid, ?, ?, ?,
                ?, ?, ?, ?,
                ?::timestamptz, ?::timestamptz, ?::timestamptz, NULL,
                NULL, NULL, NULL,
                now(), now()
            )
            """;

    private static final String DELETE_RAID_SQL =
            "DELETE FROM engagement.raids WHERE id = ?::uuid";

    private static final String DELETE_PARTICIPATIONS_BY_RAID_SQL =
            "DELETE FROM engagement.engagement_participation WHERE raid_id = ?::uuid";

    private static final DateTimeFormatter ISO_OFFSET = DateTimeFormatter.ISO_OFFSET_DATE_TIME;

    private final JdbcTemplate jdbcTemplate;

    /**
     * engagement DB 에 연결된 {@link JdbcTemplate} 으로 RaidTestFixture 를 생성한다.
     *
     * @param jdbcTemplate engagement schema 에 쓰기 권한이 있는 JdbcTemplate
     * @since 2026-05-15
     */
    public RaidTestFixture(final JdbcTemplate jdbcTemplate) {
        Objects.requireNonNull(jdbcTemplate, "jdbcTemplate must not be null");
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * 스케줄된(SCHEDULED) 공식 레이드를 직접 INSERT 한다.
     *
     * <p>후속 Issue(Mr227ScheduledAutoCancelTest) 에서 스케줄러 자동 취소 시나리오의
     * 사전 조건을 구성할 때 사용한다.
     * {@code scheduledAt} 은 현재 시각으로 설정되며, {@code endAt} 은 파라미터로 전달한다.</p>
     *
     * @param hostUserId 레이드 생성자(HOST) 사용자 UUID
     * @param endAt      레이드 종료 일시 — 이 값이 현재 시각보다 과거이면 스케줄러가 자동 취소 대상으로 처리한다
     * @return 생성된 레이드의 UUID
     * @since 2026-05-15
     */
    public UUID seedScheduledRaid(final UUID hostUserId, final OffsetDateTime endAt) {
        Objects.requireNonNull(hostUserId, "hostUserId must not be null");
        Objects.requireNonNull(endAt, "endAt must not be null");

        final UUID raidId = UUID.randomUUID();
        final OffsetDateTime now = OffsetDateTime.now();

        this.jdbcTemplate.update(
                INSERT_RAID_SQL,
                raidId.toString(),
                "OFFICIAL",
                hostUserId.toString(),
                "SCHEDULED",
                "E2E-fixture scheduled raid " + raidId,
                null,
                null, null, null,
                30,
                ISO_OFFSET.format(now),
                null,
                ISO_OFFSET.format(endAt)
        );

        return raidId;
    }

    /**
     * 활성(ACTIVE) 공식 레이드를 직접 INSERT 한다.
     *
     * <p>사진 업로드 / 삭제 시나리오의 사전 조건 레이드로 사용한다.</p>
     *
     * @param hostUserId  레이드 생성자(HOST) 사용자 UUID
     * @param scheduledAt 레이드 예정 시작 일시
     * @param endAt       레이드 종료 일시
     * @return 생성된 레이드의 UUID
     * @since 2026-05-15
     */
    public UUID seedActiveRaid(
            final UUID hostUserId,
            final OffsetDateTime scheduledAt,
            final OffsetDateTime endAt) {
        Objects.requireNonNull(hostUserId, "hostUserId must not be null");
        Objects.requireNonNull(scheduledAt, "scheduledAt must not be null");
        Objects.requireNonNull(endAt, "endAt must not be null");

        final UUID raidId = UUID.randomUUID();
        final OffsetDateTime now = OffsetDateTime.now();

        this.jdbcTemplate.update(
                INSERT_RAID_SQL,
                raidId.toString(),
                "OFFICIAL",
                hostUserId.toString(),
                "ACTIVE",
                "E2E-fixture active raid " + raidId,
                null,
                null, null, null,
                30,
                ISO_OFFSET.format(scheduledAt),
                ISO_OFFSET.format(now),
                ISO_OFFSET.format(endAt)
        );

        return raidId;
    }

    /**
     * raidId 에 해당하는 모든 참여 row 를 직접 DELETE 한다.
     *
     * <p>E2E 시나리오 cleanup 에서 {@link #deleteRaid(UUID)} 호출 전
     * FK 의존 참여 row 를 먼저 정리할 때 사용한다.
     * {@code engagement.engagement_participation.raid_id} FK 가 {@code engagement.raids.id} 를
     * 참조하므로 raids 삭제 전에 반드시 호출해야 한다.</p>
     *
     * @param raidId 참여 row 를 삭제할 레이드 UUID
     * @since 2026-05-15
     */
    public void deleteParticipationsByRaid(final UUID raidId) {
        Objects.requireNonNull(raidId, "raidId must not be null");
        this.jdbcTemplate.update(DELETE_PARTICIPATIONS_BY_RAID_SQL, raidId.toString());
    }

    /**
     * raidId 에 해당하는 레이드를 직접 DELETE 한다.
     *
     * <p>시나리오 사후 정리(cleanup)에 사용한다.
     * 외래 키 참조(engagement_participation 등)가 있으면 삭제가 실패할 수 있으므로
     * {@link #deleteParticipationsByRaid(UUID)} 를 먼저 호출하여 참조 행을 정리해야 한다.</p>
     *
     * @param raidId 삭제할 레이드 UUID
     * @since 2026-05-15
     */
    public void deleteRaid(final UUID raidId) {
        Objects.requireNonNull(raidId, "raidId must not be null");
        this.jdbcTemplate.update(DELETE_RAID_SQL, raidId.toString());
    }

    /**
     * 인증 완료(VERIFIED) 상태의 레이드 참여를 직접 INSERT 한다.
     *
     * <p>QR 토큰 인증 플로우를 우회하여 사진 업로드 시나리오의 사전 조건을 구성할 때 사용한다.
     * actor_state_at_creation 은 REGISTERED 고정이며, qr_token_used 는 e2e-fixture 값으로 기록한다.</p>
     *
     * @param raidId 참여 대상 레이드 UUID
     * @param userId 참여자 사용자 UUID
     * @return 생성된 참여 UUID
     * @since 2026-05-15
     */
    public UUID seedVerifiedParticipation(final UUID raidId, final UUID userId) {
        Objects.requireNonNull(raidId, "raidId must not be null");
        Objects.requireNonNull(userId, "userId must not be null");

        final UUID participationId = UUID.randomUUID();
        final OffsetDateTime now = OffsetDateTime.now();

        this.jdbcTemplate.update(
                """
                INSERT INTO engagement.engagement_participation (
                    id, raid_id, user_id, actor_state_at_creation,
                    status, qr_token_used,
                    applied_at, verified_at, completed_at, cancelled_at,
                    created_at, updated_at
                ) VALUES (
                    ?::uuid, ?::uuid, ?::uuid, ?,
                    ?, ?,
                    ?::timestamptz, ?::timestamptz, NULL, NULL,
                    now(), now()
                )
                """,
                participationId.toString(),
                raidId.toString(),
                userId.toString(),
                "REGISTERED",
                "VERIFIED",
                "e2e-fixture",
                ISO_OFFSET.format(now.minusMinutes(5)),
                ISO_OFFSET.format(now)
        );

        return participationId;
    }

    /**
     * raidId 에 해당하는 레이드의 상태를 COMPLETED 로 직접 UPDATE 한다.
     *
     * <p>레이드 완료 API 를 호출하면 HOST role 이 아닌 경우 권한 오류가 발생한다.
     * E2E 시나리오에서 photo lifecycle 전체 흐름을 검증하기 위해
     * DB 를 직접 수정하여 COMPLETED 전이를 시뮬레이션한다.
     * engagement-service 가 기동 중일 때는 OfficialRecordDetailResponse 의
     * projection query 가 COMPLETED 레이드를 대상으로 동작한다.</p>
     *
     * @param raidId COMPLETED 로 전이할 레이드 UUID
     * @since 2026-05-15
     */
    public void updateRaidToCompleted(final UUID raidId) {
        Objects.requireNonNull(raidId, "raidId must not be null");

        this.jdbcTemplate.update(
                """
                UPDATE engagement.raids
                   SET status = 'COMPLETED', updated_at = now()
                 WHERE id = ?::uuid
                """,
                raidId.toString()
        );
    }
}
