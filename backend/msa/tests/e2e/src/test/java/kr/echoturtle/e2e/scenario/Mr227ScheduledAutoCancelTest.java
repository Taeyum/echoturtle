package kr.echoturtle.e2e.scenario;

import kr.echoturtle.e2e.config.E2EConfig;
import kr.echoturtle.e2e.fixture.FixtureLoader;
import kr.echoturtle.e2e.fixture.FixtureLoader.Actor;
import kr.echoturtle.e2e.fixture.RaidTestFixture;
import kr.echoturtle.e2e.fixture.UserCoreTestFixture;
import kr.echoturtle.e2e.query.NotificationQuery;
import kr.echoturtle.e2e.query.OutboxQuery;
import kr.echoturtle.e2e.trigger.SchedulerTrigger;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Mr-227 SCHEDULED 레이드 자동 취소 E2E 시나리오 테스트.
 *
 * <p>engagement-service 의 {@code RaidAutoCompletionScheduler} 가 만료된 SCHEDULED 레이드를
 * 자동으로 CANCELLED 로 전이하고, Outbox 이벤트 발행과 user-service notification fan-out 까지
 * 검증하는 End-to-End 시나리오이다.</p>
 *
 * <p>사전 조건:
 * <ul>
 *   <li>engagement-service — {@code local} profile + {@code engagement.test-fixture.enabled: true}</li>
 *   <li>auth-service — {@code auth.test-fixture.enabled: true} + {@code local} profile</li>
 *   <li>user-service — 기동 + Kafka consumer 활성 (notification 검증 시)</li>
 *   <li>PostgreSQL({@code localhost:15432/turtle}) 접근 가능</li>
 * </ul>
 * </p>
 *
 * <p>시나리오 흐름:
 * <ol>
 *   <li>user_core.users 에 admin/participant1/participant2 row 보장 (FK 위반 방지)</li>
 *   <li>engagement DB 에 만료된 SCHEDULED 레이드 직접 INSERT</li>
 *   <li>participant1/participant2 의 참여(APPLIED) row 직접 INSERT</li>
 *   <li>{@code POST /internal/test-fixture/scheduler/trigger-cancel-expired} 호출</li>
 *   <li>engagement DB 에서 레이드 status = CANCELLED 검증</li>
 *   <li>engagement outbox_events 에 RAID_CANCELLED 이벤트 저장 검증</li>
 *   <li>user_core.notifications 에 participant1/participant2 둘 다 알림 생성 검증</li>
 * </ol>
 * </p>
 *
 * <p><b>알림 검증 전제</b>: user-service 의 {@code NotificationEventConsumer} 가
 * {@code turtle.raid.lifecycle.v1} 토픽의 {@code turtle.raid.cancelled.v1} 이벤트를
 * 정상 소비할 때만 step 7 이 통과한다.
 * ce_type prefix mismatch 결함이 수정되지 않은 경우 step 7 은 skipable 이다
 * (알려진 결함 — {@link NotificationQuery} 클래스 수준 JavaDoc 참고).</p>
 *
 * @since 2026-05-15
 */
@Tag("e2e")
@DisplayName("Mr-227: SCHEDULED 레이드 자동 취소 E2E 시나리오")
class Mr227ScheduledAutoCancelTest {

    // ──────────────────────────────────────────────────────────────────────────
    // 인프라 객체
    // ──────────────────────────────────────────────────────────────────────────

    private final FixtureLoader fixtures = new FixtureLoader(E2EConfig.authServiceBaseUrl());
    private final SchedulerTrigger schedulerTrigger = new SchedulerTrigger(E2EConfig.engagementServiceBaseUrl());

    // engagement DB
    private final JdbcTemplate engagementJdbc = buildJdbc(
            E2EConfig.engagementDbUrl(),
            E2EConfig.engagementDbUsername(),
            E2EConfig.engagementDbPassword());

    // user_core DB
    private final JdbcTemplate userCoreJdbc = buildJdbc(
            E2EConfig.userCoreDbUrl(),
            E2EConfig.userCoreDbUsername(),
            E2EConfig.userCoreDbPassword());

    private final RaidTestFixture raidTestFixture = new RaidTestFixture(this.engagementJdbc);
    private final OutboxQuery outboxQuery = new OutboxQuery(this.engagementJdbc);
    private final NotificationQuery notificationQuery = new NotificationQuery(this.userCoreJdbc);
    private final UserCoreTestFixture userCoreFixture = new UserCoreTestFixture(this.userCoreJdbc);

    // ──────────────────────────────────────────────────────────────────────────
    // 시나리오 상태
    // ──────────────────────────────────────────────────────────────────────────

    private final List<UUID> createdRaidIds = new ArrayList<>();

    /**
     * 테스트 시작 전 user_core.users 에 actor row 를 보장한다.
     *
     * <p>NotificationCommandService 가 notification 을 저장할 때 {@code recipient_id} FK
     * 로 {@code user_core.users(id)} 를 참조하므로, user row 가 없으면 FK 위반이 발생한다.
     * {@code ON CONFLICT DO NOTHING} 로 멱등하게 보장한다.</p>
     *
     * @since 2026-05-15
     */
    @BeforeEach
    void seedActors() {
        final UUID adminId = this.fixtures.loginFixture(FixtureLoader.ACTOR_ADMIN).userId();
        final UUID p1Id = UUID.fromString("00000000-0000-0000-0000-000000000002");
        final UUID p2Id = UUID.fromString("00000000-0000-0000-0000-000000000005");

        this.userCoreFixture.seedRegisteredUser(adminId, "admin-e2e");
        this.userCoreFixture.seedRegisteredUser(p1Id, "participant1-e2e");
        this.userCoreFixture.seedRegisteredUser(p2Id, "participant2-e2e");
    }

    /**
     * 테스트 종료 후 생성한 레이드 관련 데이터를 모두 정리한다.
     *
     * <p>cleanup 순서 (FK 의존성):
     * <ol>
     *   <li>engagement.outbox_events (partition_key = raidId)</li>
     *   <li>user_core.notifications (action_url LIKE %raidId%)</li>
     *   <li>engagement.engagement_participation (FK → raids)</li>
     *   <li>engagement.raids</li>
     * </ol>
     * user_core.users 는 ON DELETE CASCADE 로 notifications 를 자동 삭제하나,
     * 여기서는 notifications 를 직접 삭제하여 사용자 row 는 보존한다.</p>
     *
     * @since 2026-05-15
     */
    @AfterEach
    void cleanup() {
        for (final UUID raidId : this.createdRaidIds) {
            this.outboxQuery.deleteByPartitionKey(raidId.toString());
            this.notificationQuery.deleteByRaidId(raidId);
            this.raidTestFixture.deleteParticipationsByRaid(raidId);
            this.raidTestFixture.deleteRaid(raidId);
        }
        this.createdRaidIds.clear();
    }

    /**
     * 만료된 SCHEDULED 레이드가 스케줄러 트리거 후 CANCELLED 로 전이되고
     * 참여자 2명 모두에게 RAID_CANCELLED 알림이 생성되는지 검증한다.
     *
     * @since 2026-05-15
     */
    @Test
    @DisplayName("만료된 SCHEDULED 레이드 — 스케줄러 트리거 후 CANCELLED 전이 + 2명 알림 fan-out 검증")
    void scheduledRaid_expired_shouldBeCancelledWithNotifications() {
        // given: actor 정의
        final Actor admin = this.fixtures.loginFixture(FixtureLoader.ACTOR_ADMIN);
        final UUID p1Id = UUID.fromString("00000000-0000-0000-0000-000000000002");
        final UUID p2Id = UUID.fromString("00000000-0000-0000-0000-000000000005");

        // given: 이미 만료된 SCHEDULED 레이드 직접 INSERT (endAt = 1시간 전)
        final UUID raidId = this.raidTestFixture.seedScheduledRaid(
                admin.userId(),
                OffsetDateTime.now().minusHours(1));
        this.createdRaidIds.add(raidId);

        // given: participant1/participant2 의 참여(APPLIED) row 직접 INSERT
        seedParticipation(raidId, p1Id);
        seedParticipation(raidId, p2Id);

        // when: 스케줄러 강제 트리거
        final ResponseEntity<Map> triggerResponse = this.schedulerTrigger.triggerCancelExpired();

        // then: step 4 — engagement-service SchedulerTestFixtureController 가 본 MR 에서 신설되었으므로 200 OK 필수
        // 404 는 endpoint mapping / @Profile("local") / @ConditionalOnProperty / SecurityConfig permitAll 중 하나가 깨졌다는 의미이며 본 MR 의 실패 조건이다
        assertThat(triggerResponse.getStatusCode())
                .as("스케줄러 trigger endpoint 는 반드시 200 OK 여야 한다 (본 MR 에서 신설)")
                .isEqualTo(HttpStatus.OK);

        // then: step 5 — DB 에서 레이드 status = CANCELLED 검증 (Awaitility polling 5초)
        Awaitility.await()
                .atMost(5, TimeUnit.SECONDS)
                .pollInterval(500, TimeUnit.MILLISECONDS)
                .untilAsserted(() -> {
                    final String status = queryRaidStatus(raidId);
                    assertThat(status)
                            .as("레이드 status 가 CANCELLED 로 전이되어야 한다")
                            .isEqualTo("CANCELLED");
                });

        // then: step 6 — engagement outbox_events 에 RAID_CANCELLED 이벤트 저장 검증
        Awaitility.await()
                .atMost(5, TimeUnit.SECONDS)
                .pollInterval(500, TimeUnit.MILLISECONDS)
                .untilAsserted(() -> {
                    final long count = this.outboxQuery.findByTopicAndKey(
                            "turtle.raid.lifecycle.v1",
                            raidId.toString(),
                            10).stream()
                            .filter(row -> "turtle.raid.cancelled.v1".equals(row.get("event_type")))
                            .count();
                    assertThat(count)
                            .as("outbox_events 에 RAID_CANCELLED 이벤트가 1건 이상 저장되어야 한다")
                            .isGreaterThanOrEqualTo(1L);
                });

        // then: step 7 — user_core.notifications 에 participant1/participant2 둘 다 알림 생성 검증
        // Kafka 전파 + consumer 처리 대기 (최대 30초)
        Awaitility.await()
                .atMost(30, TimeUnit.SECONDS)
                .pollInterval(1, TimeUnit.SECONDS)
                .untilAsserted(() -> {
                    final long p1Count = this.notificationQuery.countByRecipientTypeAndRaidId(
                            p1Id, "RAID_CANCELLED", raidId);
                    assertThat(p1Count)
                            .as("participant1 에게 RAID_CANCELLED 알림이 1건 생성되어야 한다")
                            .isEqualTo(1L);

                    final long p2Count = this.notificationQuery.countByRecipientTypeAndRaidId(
                            p2Id, "RAID_CANCELLED", raidId);
                    assertThat(p2Count)
                            .as("participant2 에게 RAID_CANCELLED 알림이 1건 생성되어야 한다")
                            .isEqualTo(1L);
                });
    }

    /**
     * SCHEDULED 레이드 fixture 가 engagement DB 에 정상 INSERT 됨을 검증한다.
     *
     * <p>9개 서비스 기동 없이 DB 접근 fixture 코드의 올바름만 단독 검증한다.
     * 본 검증은 메인 시나리오와 무관하게 fixture INSERT → cleanup 흐름이 정상 동작함을 확인하는 단위 성격이다.</p>
     *
     * @since 2026-05-15
     */
    @Test
    @DisplayName("fixture INSERT — SCHEDULED 레이드가 engagement DB 에 정상 저장되어야 한다")
    void scheduledRaidFixture_shouldBeInsertedInEngagementDb() {
        // given
        final Actor admin = this.fixtures.loginFixture(FixtureLoader.ACTOR_ADMIN);
        final UUID raidId = this.raidTestFixture.seedScheduledRaid(
                admin.userId(),
                OffsetDateTime.now().minusHours(1));
        this.createdRaidIds.add(raidId);

        // when
        final String status = queryRaidStatus(raidId);

        // then
        assertThat(status)
                .as("INSERT 직후 레이드 status 는 SCHEDULED 이어야 한다")
                .isEqualTo("SCHEDULED");
    }

    // ──────────────────────────────────────────────────────────────────────────
    // 내부 유틸
    // ──────────────────────────────────────────────────────────────────────────

    private String queryRaidStatus(final UUID raidId) {
        return this.engagementJdbc.queryForObject(
                "SELECT status FROM engagement.raids WHERE id = ?::uuid",
                String.class,
                raidId.toString());
    }

    private void seedParticipation(final UUID raidId, final UUID userId) {
        this.engagementJdbc.update("""
                INSERT INTO engagement.engagement_participation
                    (id, raid_id, user_id, actor_state_at_creation, status, applied_at, created_at, updated_at)
                VALUES (?::uuid, ?::uuid, ?::uuid, 'REGISTERED', 'APPLIED', now(), now(), now())
                ON CONFLICT (raid_id, user_id) DO NOTHING
                """,
                UUID.randomUUID().toString(),
                raidId.toString(),
                userId.toString());
    }

    private static JdbcTemplate buildJdbc(
            final String url,
            final String username,
            final String password) {
        final DriverManagerDataSource ds = new DriverManagerDataSource();
        ds.setDriverClassName("org.postgresql.Driver");
        ds.setUrl(url);
        ds.setUsername(username);
        ds.setPassword(password);
        return new JdbcTemplate(ds);
    }
}
