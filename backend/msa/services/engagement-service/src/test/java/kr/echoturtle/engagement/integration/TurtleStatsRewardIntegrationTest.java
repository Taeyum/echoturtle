package kr.echoturtle.engagement.integration;

import kr.echoturtle.common.event.OutboxEntity;
import kr.echoturtle.common.event.OutboxRepository;
import kr.echoturtle.common.event.TurtleTopics;
import kr.echoturtle.engagement.application.ActivityLogService;
import kr.echoturtle.engagement.application.TurtleStatsService;
import kr.echoturtle.engagement.domain.ActivityLog;
import kr.echoturtle.engagement.domain.ActivityType;
import kr.echoturtle.engagement.domain.Badge;
import kr.echoturtle.engagement.domain.TurtleStats;
import kr.echoturtle.engagement.infrastructure.persistence.ActivityLogRepository;
import kr.echoturtle.engagement.infrastructure.persistence.BadgeRepository;
import kr.echoturtle.engagement.infrastructure.persistence.UserBadgeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Limit;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 거북이 통계 보상 통합 테스트.
 *
 * <p>포인트 적립 → 뱃지 수여 → BadgeAwardedEvent Outbox 적재 시나리오를 검증한다.
 * BadgePolicy 5 축 평가 중 연속 인증 일수(streak) 시나리오와 중복 수여 방지를 포함한다.</p>
 *
 * <p>{@code @Transactional} 을 사용하지 않는다 — 트랜잭션 내에서 rollback 처리 시
 * Outbox 레코드가 실제로 commit 되지 않아 이벤트 적재 검증이 불가능하다.
 * 대신 {@link BeforeEach} cleanup 으로 테스트 격리를 유지한다.</p>
 *
 * @since 2026-05-20
 */
@Tag("integration")
@DisplayName("TurtleStats 보상 통합 테스트")
class TurtleStatsRewardIntegrationTest extends EngagementIntegrationTestBase {

    @Autowired
    private TurtleStatsService turtleStatsService;

    @Autowired
    private BadgeRepository badgeRepository;

    @Autowired
    private OutboxRepository outboxRepository;

    @Autowired
    private UserBadgeRepository userBadgeRepository;

    @Autowired
    private ActivityLogRepository activityLogRepository;

    @Autowired
    private ActivityLogService activityLogService;

    @BeforeEach
    void cleanupBadgeData() {
        // 통합 테스트 간 user_badges / activity_log 격리
        userBadgeRepository.deleteAll();
        activityLogRepository.deleteAll();
    }

    // ─── 기존 케이스 보존 ──────────────────────────────────────────────────────

    @Test
    @DisplayName("뱃지 임계값 달성 시 awardEligibleBadges 가 BadgeAwardedEvent 를 Outbox 에 적재한다")
    void awardEligibleBadges_achievesThreshold_outboxHasBadgeAwardedEvent() {
        // given — 뱃지 마스터 데이터 준비 (V011~V014 seeded 뱃지 외 임시 뱃지)
        final UUID badgeId = UUID.randomUUID();
        final Badge badge = Badge.builder()
                .id(badgeId)
                .code("INTEGRATION_TEST_BADGE_" + badgeId.toString().substring(0, 8))
                .title("통합 테스트 뱃지")
                .pointThreshold(100)
                .build();
        this.badgeRepository.save(badge);

        final UUID userId = UUID.randomUUID();

        // PARTICIPATION_APPLIED 로그 적재 → applied=1 → BadgePolicy 가 FIRST_PARTICIPATION 포함
        this.activityLogService.record(userId, ActivityType.PARTICIPATION_APPLIED,
                null, "신청", null, 5, OffsetDateTime.now());

        // when — 포인트 적립 (임계값 100 달성)
        final TurtleStats stats = this.turtleStatsService.addPoints(userId, 150);
        assertThat(stats.getTotalPoints()).isEqualTo(150);

        // when — 뱃지 수여
        final List<Badge> awarded = this.turtleStatsService.awardEligibleBadges(
                userId, stats.getTotalPoints(), null);

        // then — 임시 뱃지가 수여됨
        assertThat(awarded.stream().map(Badge::getId)).contains(badgeId);

        // then — BadgeAwardedEvent Outbox 적재
        final List<OutboxEntity> badgeEvents = this.outboxRepository.findAll()
                .stream()
                .filter(e -> "Badge".equals(e.getAggregateType()))
                .filter(e -> userId.toString().equals(e.getPartitionKey()))
                .toList();
        assertThat(badgeEvents).isNotEmpty();
        assertThat(badgeEvents).allMatch(e -> e.getPublishedAt() == null);
    }

    @Test
    @DisplayName("임계값 미달 시 HIGH_THRESHOLD_BADGE 는 수여되지 않는다")
    void awardEligibleBadges_belowThreshold_noOutboxEvent() {
        // given — pointThreshold=1000 의 뱃지 등록 (totalPoints=50 으로 임계값 미달)
        final UUID badgeId = UUID.randomUUID();
        final Badge badge = Badge.builder()
                .id(badgeId)
                .code("HIGH_THRESHOLD_BADGE_" + badgeId.toString().substring(0, 8))
                .title("고임계값 뱃지")
                .pointThreshold(1000)
                .build();
        this.badgeRepository.save(badge);

        final UUID userId = UUID.randomUUID();

        // when — 임계값(1000) 미달 포인트(50) 로 수여 시도
        final List<Badge> awarded = this.turtleStatsService.awardEligibleBadges(userId, 50, null);

        // then — HIGH_THRESHOLD_BADGE 는 수여 목록에 포함되지 않아야 한다.
        assertThat(awarded)
                .extracting(Badge::getId)
                .doesNotContain(badgeId);

        // then — HIGH_THRESHOLD_BADGE 에 대한 Outbox 이벤트가 없어야 한다.
        final boolean hasHighThresholdBadgeEvent = this.outboxRepository.findAll()
                .stream()
                .filter(e -> "Badge".equals(e.getAggregateType()))
                .filter(e -> userId.toString().equals(e.getPartitionKey()))
                .anyMatch(e -> e.getPayload().contains(badgeId.toString()));
        assertThat(hasHighThresholdBadgeEvent).isFalse();
    }

    // ─── streak 시나리오 ───────────────────────────────────────────────────────

    @Nested
    @DisplayName("streak 시나리오")
    class StreakScenario {

        @Test
        @DisplayName("3일 연속 PARTICIPATION_VERIFIED 로그 적재 후 awardEligibleBadges → FIRST_RUNNER 수여")
        void streak_3days_firstRunnerAwarded() {
            // given — 3 일 연속 PARTICIPATION_VERIFIED ActivityLog 수동 적재
            final UUID userId = UUID.randomUUID();
            final ZoneId kst = ZoneId.of("Asia/Seoul");
            final OffsetDateTime day1 = OffsetDateTime.now(kst).minusDays(2).withHour(10);
            final OffsetDateTime day2 = OffsetDateTime.now(kst).minusDays(1).withHour(10);
            final OffsetDateTime day3 = OffsetDateTime.now(kst).withHour(10);

            activityLogService.record(userId, ActivityType.PARTICIPATION_VERIFIED,
                    null, "인증 d1", null, 20, day1);
            activityLogService.record(userId, ActivityType.PARTICIPATION_VERIFIED,
                    null, "인증 d2", null, 20, day2);
            activityLogService.record(userId, ActivityType.PARTICIPATION_VERIFIED,
                    null, "인증 d3", null, 20, day3);

            // V012 seed — FIRST_RUNNER(streak=3) 는 이미 badges 테이블에 있음
            final Badge firstRunner = badgeRepository.findByCode("FIRST_RUNNER")
                    .orElseThrow(() -> new IllegalStateException("V012 seed FIRST_RUNNER 미존재"));

            // when
            final List<Badge> awarded = turtleStatsService.awardEligibleBadges(userId, 0, null);

            // then — FIRST_RUNNER 수여됨
            assertThat(awarded.stream().map(Badge::getCode))
                    .contains("FIRST_RUNNER");

            // then — user_badges 에 row 적재됨
            assertThat(userBadgeRepository.existsByUserIdAndBadgeId(userId, firstRunner.getId()))
                    .isTrue();

            // then — BADGE_AWARDED ActivityLog 적재됨
            final List<ActivityLog> badgeLogs = activityLogRepository
                    .findByUserIdOrderByIdDesc(userId, Limit.unlimited())
                    .stream()
                    .filter(l -> l.getActivityType() == ActivityType.BADGE_AWARDED)
                    .toList();
            assertThat(badgeLogs).isNotEmpty();
            assertThat(badgeLogs.stream().map(ActivityLog::getRefId))
                    .contains(firstRunner.getId());
        }

        @Test
        @DisplayName("같은 사용자에 두 번째 awardEligibleBadges 호출 시 FIRST_RUNNER 중복 수여 안 됨")
        void streak_secondCall_noDuplicateAward() {
            // given — 3 일 연속 로그
            final UUID userId = UUID.randomUUID();
            final ZoneId kst = ZoneId.of("Asia/Seoul");
            activityLogService.record(userId, ActivityType.PARTICIPATION_VERIFIED,
                    null, "인증 d1", null, 20, OffsetDateTime.now(kst).minusDays(2).withHour(10));
            activityLogService.record(userId, ActivityType.PARTICIPATION_VERIFIED,
                    null, "인증 d2", null, 20, OffsetDateTime.now(kst).minusDays(1).withHour(10));
            activityLogService.record(userId, ActivityType.PARTICIPATION_VERIFIED,
                    null, "인증 d3", null, 20, OffsetDateTime.now(kst).withHour(10));

            final Badge firstRunner = badgeRepository.findByCode("FIRST_RUNNER")
                    .orElseThrow(() -> new IllegalStateException("V012 seed FIRST_RUNNER 미존재"));

            // when — 첫 번째 호출 (수여)
            final List<Badge> firstCall = turtleStatsService.awardEligibleBadges(userId, 0, null);
            assertThat(firstCall.stream().map(Badge::getCode)).contains("FIRST_RUNNER");

            // when — 두 번째 호출 (중복 방지)
            final List<Badge> secondCall = turtleStatsService.awardEligibleBadges(userId, 0, null);

            // then — FIRST_RUNNER 는 두 번째 호출에서 수여되지 않음
            assertThat(secondCall.stream().map(Badge::getCode))
                    .doesNotContain("FIRST_RUNNER");

            // then — user_badges 에 FIRST_RUNNER row 는 1건만 존재
            final long firstRunnerCount = userBadgeRepository.findByUserIdOrderByAwardedAtDesc(userId)
                    .stream()
                    .filter(ub -> ub.getBadgeId().equals(firstRunner.getId()))
                    .count();
            assertThat(firstRunnerCount).isEqualTo(1);
        }
    }
}
