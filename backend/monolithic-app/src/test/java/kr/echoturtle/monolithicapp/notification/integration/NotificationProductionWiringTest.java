package kr.echoturtle.monolithicapp.notification.integration;

import kr.echoturtle.monolithicapp._support.AbstractIntegrationTest;
import kr.echoturtle.monolithicapp.engagement.application.ParticipationService;
import kr.echoturtle.monolithicapp.engagement.application.RaidActor;
import kr.echoturtle.monolithicapp.engagement.application.RaidLifecycleService;
import kr.echoturtle.monolithicapp.engagement.application.RaidStartReminderService;
import kr.echoturtle.monolithicapp.engagement.dto.QrVerifyRequest;
import kr.echoturtle.monolithicapp.notification.integration._support.NotificationIntegrationFixtures;
import kr.echoturtle.monolithicapp.notification.integration._support.NotificationIntegrationFixtures.RaidWithParticipantFixture;
import kr.echoturtle.monolithicapp.notification.integration._support.NotificationTestQueries;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.OffsetDateTime;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 실제 도메인 흐름에서 알림 발송이 올바르게 연결되는지 검증하는 통합 테스트.
 *
 * <p>레이드 상태 변화와 참여 인증 흐름이 각각 알림 row를 생성하는지 확인한다.</p>
 *
 * @since 2026-04-28
 */
class NotificationProductionWiringTest extends AbstractIntegrationTest {

    @Autowired
    private RaidLifecycleService raidLifecycleService;

    @Autowired
    private ParticipationService participationService;

    @Autowired
    private RaidStartReminderService raidStartReminderService;

    @Autowired
    private NotificationIntegrationFixtures fixtures;

    @Autowired
    private NotificationTestQueries notificationTestQueries;

    @Nested
    @DisplayName("레이드 종료 알림 wire-up")
    class RaidStartWiring {

        @Test
        @DisplayName("activateRaid 호출 시 verified participant에게 RAID_START 알림을 생성한다")
        void activateRaid_createsRaidStartNotification() {
            final RaidWithParticipantFixture fixture =
                    fixtures.createScheduledRaidWithAppliedRegisteredParticipant(OffsetDateTime.now().plusMinutes(10));

            raidLifecycleService.activateRaid(fixture.raidId(),
                    new RaidActor(fixture.managerId(), Set.of("ROLE_USER"), false));

            awaitNotification(fixture.participantUserId(), "RAID_START:" + fixture.raidId());
            final boolean exists = notificationTestQueries.existsByUserIdAndDedupKey(
                    fixture.participantUserId(),
                    "RAID_START:" + fixture.raidId()
            );
            assertThat(exists).isTrue();
        }
    }

    @Nested
    @DisplayName("raid start reminder notification wire-up")
    class RaidStartReminderWiring {

        @Test
        @DisplayName("24시간 전 reminder가 applied participant에게 생성된다")
        void sendDueReminders_creates24HourReminderNotification() {
            final OffsetDateTime now = OffsetDateTime.now().withSecond(0).withNano(0);
            final RaidWithParticipantFixture fixture =
                    fixtures.createScheduledRaidWithAppliedRegisteredParticipant(now.plusHours(24));

            raidStartReminderService.sendDueReminders(now);

            final boolean exists = notificationTestQueries.existsByUserIdAndDedupKey(
                    fixture.participantUserId(),
                    "RAID_START_REMINDER:" + fixture.raidId() + ":24"
            );
            assertThat(exists).isTrue();
        }
    }

    @Nested
    @DisplayName("raid cancellation notification wire-up")
    class RaidCancelledWiring {

        @Test
        @DisplayName("cancelRaid 호출 시 participant에게 RAID_CANCELLED 알림이 생성된다")
        void cancelRaid_createsRaidCancelledNotification() {
            final RaidWithParticipantFixture fixture =
                    fixtures.createCancellableScheduledRaidWithVerifiedRegisteredParticipant();

            raidLifecycleService.cancelRaid(fixture.raidId(),
                    new RaidActor(fixture.managerId(), Set.of("ROLE_USER"), false));

            awaitNotification(fixture.participantUserId(), "RAID_CANCELLED:" + fixture.raidId());
            final boolean exists = notificationTestQueries.existsByUserIdAndDedupKey(
                    fixture.participantUserId(),
                    "RAID_CANCELLED:" + fixture.raidId()
            );
            assertThat(exists).isTrue();
        }
    }

    @Nested
    @DisplayName("participation approval notification wire-up")
    class ParticipationApprovedWiring {

        @Test
        @DisplayName("verify 호출 시 participant에게 PARTICIPATION_APPROVED 알림이 생성된다")
        void verify_createsParticipationApprovedNotification() {
            final RaidWithParticipantFixture fixture =
                    fixtures.createActiveRaidWithAppliedRegisteredParticipant();

            participationService.verify(
                    fixture.participation().getId(),
                    new QrVerifyRequest(fixture.activeQrToken()),
                    fixture.participantUserId()
            );

            awaitNotification(fixture.participantUserId(),
                    "PARTICIPATION_APPROVED:" + fixture.participation().getId());
            final boolean exists = notificationTestQueries.existsByUserIdAndDedupKey(
                    fixture.participantUserId(),
                    "PARTICIPATION_APPROVED:" + fixture.participation().getId()
            );
            assertThat(exists).isTrue();
        }
    }

    @Nested
    @DisplayName("raid end notification wire-up")
    class RaidEndWiring {

        @Test
        @DisplayName("completeRaid 호출 시 검증 참여자에게 RAID_END 알림이 생성된다")
        void completeRaid_createsRaidEndNotification() {
            // given
            final RaidWithParticipantFixture fixture =
                    fixtures.createActiveRaidWithVerifiedRegisteredParticipant();

            // when
            raidLifecycleService.completeRaid(fixture.raidId(),
                    new RaidActor(fixture.managerId(), Set.of("ROLE_USER"), false));

            // then
            awaitNotification(fixture.participantUserId(), "RAID_END:" + fixture.raidId());
            final boolean exists = notificationTestQueries.existsByUserIdAndDedupKey(
                    fixture.participantUserId(),
                    "RAID_END:" + fixture.raidId()
            );
            assertThat(exists)
                    .as("레이드 종료 후 검증 참여자에게 RAID_END 알림이 존재해야 한다")
                    .isTrue();
        }
    }

    private void awaitNotification(final java.util.UUID userId, final String dedupKey) {
        for (int i = 0; i < 20; i++) {
            if (notificationTestQueries.existsByUserIdAndDedupKey(userId, dedupKey)) {
                return;
            }
            try {
                Thread.sleep(100L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }
}
