package kr.echoturtle.monolithicapp.notification.integration;

import kr.echoturtle.monolithicapp._support.AbstractIntegrationTest;
import kr.echoturtle.monolithicapp.engagement.application.RaidLifecycleService;
import kr.echoturtle.monolithicapp.engagement.application.TurtleStatsWriter;
import kr.echoturtle.monolithicapp.engagement.application.policy.BadgePolicy;
import kr.echoturtle.monolithicapp.notification.integration._support.NotificationIntegrationFixtures;
import kr.echoturtle.monolithicapp.notification.integration._support.NotificationIntegrationFixtures.RaidWithParticipantFixture;
import kr.echoturtle.monolithicapp.notification.integration._support.NotificationTestQueries;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;

/**
 * 실제 도메인 흐름에서 알림 발송이 올바르게 연결되는지 검증하는 통합 테스트.
 *
 * <p>레이드 종료 흐름({@link RaidLifecycleService#completeRaid})과
 * 포인트 적립 흐름({@link TurtleStatsWriter#settleOne})이 각각 알림 row를 생성하는지 확인한다.</p>
 *
 * @since 2026-04-28
 */
class NotificationProductionWiringTest extends AbstractIntegrationTest {

    @Autowired
    private RaidLifecycleService raidLifecycleService;

    @Autowired
    private TurtleStatsWriter turtleStatsWriter;

    @MockitoSpyBean
    private BadgePolicy badgePolicy;

    @Autowired
    private NotificationIntegrationFixtures fixtures;

    @Autowired
    private NotificationTestQueries notificationTestQueries;

    @AfterEach
    void resetMocks() {
        reset(this.badgePolicy);
    }

    @Nested
    @DisplayName("레이드 종료 알림 wire-up")
    class RaidEndWiring {

        @Test
        @DisplayName("completeRaid 호출 시 검증 참여자에게 RAID_END 알림이 생성된다")
        void completeRaid_createsRaidEndNotification() {
            // given
            final RaidWithParticipantFixture fixture =
                    fixtures.createActiveRaidWithVerifiedRegisteredParticipant();

            // when
            raidLifecycleService.completeRaid(fixture.raidId(), fixture.managerId());

            // then
            final boolean exists = notificationTestQueries.existsByUserIdAndDedupKey(
                    fixture.participantUserId(),
                    "RAID_END:" + fixture.raidId()
            );
            assertThat(exists)
                    .as("레이드 종료 후 검증 참여자에게 RAID_END 알림이 존재해야 한다")
                    .isTrue();
        }
    }

    @Nested
    @DisplayName("포인트 적립 알림 wire-up")
    class PointsEarnedWiring {

        @Test
        @DisplayName("settleOne 호출 시 사용자에게 POINTS_EARNED 알림이 생성된다")
        void settleOne_createsPointsEarnedNotification() {
            // given
            final RaidWithParticipantFixture fixture =
                    fixtures.createActiveRaidWithVerifiedRegisteredParticipant();

            // when
            turtleStatsWriter.settleOne(fixture.participation());

            // then
            final boolean exists = notificationTestQueries.existsByUserIdAndDedupKey(
                    fixture.participantUserId(),
                    "POINTS_EARNED:RAID_COMPLETED:" + fixture.raidId()
            );
            assertThat(exists)
                    .as("포인트 적립 후 사용자에게 POINTS_EARNED 알림이 존재해야 한다")
                    .isTrue();
        }

        @Test
        @DisplayName("settleOne 에서 예외 발생 시 포인트 적립 알림이 롤백된다")
        void settleOne_rollback_pointsEarnedRolledBack() {
            // given
            final RaidWithParticipantFixture fixture =
                    fixtures.createActiveRaidWithVerifiedRegisteredParticipant();

            // BadgePolicy.evaluateBadgesToAward 가 예외를 던지도록 설정 — settleOne REQUIRES_NEW 트랜잭션 롤백 유도
            doThrow(new RuntimeException("뱃지 평가 실패 — 의도적 롤백 유도"))
                    .when(badgePolicy).evaluateBadgesToAward(anyInt());

            // when
            try {
                turtleStatsWriter.settleOne(fixture.participation());
            } catch (RuntimeException ignored) {
                // 예외는 예상된 동작
            }

            // then: REQUIRES_NEW 트랜잭션이 롤백되어 알림 row가 없어야 한다
            final int count = notificationTestQueries.countByUserId(fixture.participantUserId());
            assertThat(count)
                    .as("settleOne 트랜잭션 롤백 시 알림 row가 존재하지 않아야 한다")
                    .isZero();
        }
    }
}
