package kr.echoturtle.engagement.integration;

import kr.echoturtle.common.event.OutboxEntity;
import kr.echoturtle.common.event.OutboxRepository;
import kr.echoturtle.common.event.TurtleTopics;
import kr.echoturtle.engagement.application.TurtleStatsService;
import kr.echoturtle.engagement.domain.Badge;
import kr.echoturtle.engagement.domain.TurtleStats;
import kr.echoturtle.engagement.infrastructure.persistence.BadgeRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 거북이 통계 보상 통합 테스트.
 *
 * <p>포인트 적립 → 뱃지 수여 → BadgeAwardedEvent Outbox 적재 시나리오를 검증한다.</p>
 *
 * <p>{@code @Transactional} 을 사용하지 않는다 — 트랜잭션 내에서 rollback 처리 시
 * Outbox 레코드가 실제로 commit 되지 않아 이벤트 적재 검증이 불가능하다.
 * 대신 {@link BeforeEach} cleanup 으로 테스트 격리를 유지한다.</p>
 *
 * @since 2026-05-11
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

    @Test
    @DisplayName("뱃지 임계값 달성 시 awardEligibleBadges 가 BadgeAwardedEvent 를 Outbox 에 적재한다")
    void awardEligibleBadges_achievesThreshold_outboxHasBadgeAwardedEvent() {
        // given — 뱃지 마스터 데이터 준비
        final UUID badgeId = UUID.randomUUID();
        final Badge badge = Badge.builder()
                .id(badgeId)
                .code("INTEGRATION_TEST_BADGE_" + badgeId.toString().substring(0, 8))
                .title("통합 테스트 뱃지")
                .pointThreshold(100)
                .build();
        this.badgeRepository.save(badge);

        final UUID userId = UUID.randomUUID();

        // when — 포인트 적립 (임계값 100 달성)
        final TurtleStats stats = this.turtleStatsService.addPoints(userId, 150);
        assertThat(stats.getTotalPoints()).isEqualTo(150);

        // when — 뱃지 수여
        final List<Badge> awarded = this.turtleStatsService.awardEligibleBadges(
                userId, stats.getTotalPoints(), null);

        // then — 뱃지 수여됨
        assertThat(awarded).hasSizeGreaterThanOrEqualTo(1);
        assertThat(awarded.stream().map(Badge::getId)).contains(badgeId);

        // then — BadgeAwardedEvent Outbox 적재 (beforeEach 에서 deleteAll 후 검증)
        final List<OutboxEntity> badgeEvents = this.outboxRepository.findAll()
                .stream()
                .filter(e -> TurtleTopics.RAID_LIFECYCLE_V1.equals(e.getTopic()))
                .filter(e -> e.getAggregateType().equals("Badge"))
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
        // 공유 DB 환경에서는 다른 테스트가 저장한 저임계값 뱃지가 잔류하므로
        // awarded.isEmpty() 대신 badgeId 기준으로 검증한다.
        assertThat(awarded)
                .extracting(Badge::getId)
                .doesNotContain(badgeId);

        // then — HIGH_THRESHOLD_BADGE 에 대한 Outbox 이벤트가 없어야 한다.
        // partitionKey=userId 와 aggregateType=Badge 로 1차 필터 후,
        // payload 에 badgeId 가 포함된 레코드만 확인한다.
        // 다른 테스트가 삽입한 저임계값 뱃지의 Outbox 이벤트는 badgeId 가 다르므로 제외된다.
        final boolean hasHighThresholdBadgeEvent = this.outboxRepository.findAll()
                .stream()
                .filter(e -> "Badge".equals(e.getAggregateType()))
                .filter(e -> userId.toString().equals(e.getPartitionKey()))
                .anyMatch(e -> e.getPayload().contains(badgeId.toString()));
        assertThat(hasHighThresholdBadgeEvent).isFalse();
    }
}
