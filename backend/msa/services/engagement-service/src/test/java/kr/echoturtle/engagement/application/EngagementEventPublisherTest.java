package kr.echoturtle.engagement.application;

import kr.echoturtle.common.domain.UuidV7Generator;
import kr.echoturtle.common.event.CloudEventEnvelope;
import kr.echoturtle.common.event.OutboxPublisher;
import kr.echoturtle.common.event.TurtleTopics;
import kr.echoturtle.engagement.application.event.BadgeAwardedEvent;
import kr.echoturtle.engagement.application.event.ParticipationAppliedEvent;
import kr.echoturtle.engagement.application.event.ParticipationCompletedEvent;
import kr.echoturtle.engagement.application.event.ParticipationVerifiedEvent;
import kr.echoturtle.engagement.application.event.RaidActivatedEvent;
import kr.echoturtle.engagement.application.event.RaidCompletedEvent;
import kr.echoturtle.engagement.application.event.RaidCreatedEvent;
import kr.echoturtle.engagement.domain.ActorState;
import kr.echoturtle.engagement.domain.RaidType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * EngagementEventPublisher 단위 테스트.
 *
 * <p>7종 이벤트별 (1) OutboxPublisher 호출, (2) topic 정확성, (3) aggregateType 매핑,
 * (4) envelope 구조를 검증한다.</p>
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("EngagementEventPublisher 단위 테스트")
class EngagementEventPublisherTest {

    @Mock
    OutboxPublisher outboxPublisher;

    @Mock
    UuidV7Generator uuidV7Generator;

    @Mock
    Clock systemClock;

    @InjectMocks
    EngagementEventPublisher eventPublisher;

    private void stubClock() {
        when(systemClock.instant()).thenReturn(Instant.now());
        when(systemClock.getZone()).thenReturn(ZoneOffset.UTC);
    }

    private void stubUuid(final UUID id) {
        when(uuidV7Generator.next()).thenReturn(id);
    }

    // ─── Happy Path ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: 이벤트별 Outbox 저장 검증")
    class HappyPath {

        @Test
        @DisplayName("publish(RaidCreatedEvent) — topic=RAID_LIFECYCLE_V1, ce_type=turtle.raid.created.v1 로 OutboxPublisher 를 호출한다")
        void publish_raidCreated_callsOutboxPublisherWithCorrectTopicAndCeType() {
            // given
            final UUID eventId = UUID.randomUUID();
            stubClock();
            stubUuid(eventId);
            final RaidCreatedEvent event = new RaidCreatedEvent(
                    UUID.randomUUID(), RaidType.CITIZEN, UUID.randomUUID(),
                    OffsetDateTime.now(), OffsetDateTime.now().plusHours(2), OffsetDateTime.now());
            final ArgumentCaptor<String> topicCaptor = ArgumentCaptor.forClass(String.class);
            final ArgumentCaptor<CloudEventEnvelope> envelopeCaptor =
                    ArgumentCaptor.forClass(CloudEventEnvelope.class);

            // when
            eventPublisher.publish(event);

            // then
            verify(outboxPublisher).publish(
                    eq("Raid"),
                    any(String.class),
                    topicCaptor.capture(),
                    envelopeCaptor.capture(),
                    any(String.class),
                    eq(null),
                    eq(null)
            );
            assertThat(topicCaptor.getValue()).isEqualTo(TurtleTopics.RAID_LIFECYCLE_V1);
            final CloudEventEnvelope captured = envelopeCaptor.getValue();
            assertThat(captured.type()).isEqualTo("turtle.raid.created.v1");
            assertThat(captured.source()).isEqualTo("/turtle/engagement-service");
            assertThat(captured.specversion()).isEqualTo(CloudEventEnvelope.SPEC_VERSION);
            assertThat(captured.data()).isEqualTo(event);
        }

        @Test
        @DisplayName("publish(RaidActivatedEvent) — topic=RAID_LIFECYCLE_V1, ce_type=turtle.raid.activated.v1 로 OutboxPublisher 를 호출한다")
        void publish_raidActivated_callsOutboxPublisherWithCorrectTopicAndCeType() {
            // given
            stubClock();
            stubUuid(UUID.randomUUID());
            final RaidActivatedEvent event = new RaidActivatedEvent(UUID.randomUUID(), RaidType.OFFICIAL, OffsetDateTime.now());
            final ArgumentCaptor<String> topicCaptor = ArgumentCaptor.forClass(String.class);
            final ArgumentCaptor<CloudEventEnvelope> envelopeCaptor =
                    ArgumentCaptor.forClass(CloudEventEnvelope.class);

            // when
            eventPublisher.publish(event);

            // then
            verify(outboxPublisher).publish(
                    eq("Raid"), any(), topicCaptor.capture(), envelopeCaptor.capture(), any(), eq(null), eq(null));
            assertThat(topicCaptor.getValue()).isEqualTo(TurtleTopics.RAID_LIFECYCLE_V1);
            assertThat(envelopeCaptor.getValue().type()).isEqualTo("turtle.raid.activated.v1");
        }

        @Test
        @DisplayName("publish(RaidCompletedEvent) — aggregateType=Raid, topic=RAID_LIFECYCLE_V1, ce_type=turtle.raid.completed.v1")
        void publish_raidCompleted_correctAggregateTypeAndCeType() {
            // given
            stubClock();
            stubUuid(UUID.randomUUID());
            final RaidCompletedEvent event = new RaidCompletedEvent(
                    UUID.randomUUID(), RaidType.OFFICIAL, OffsetDateTime.now(),
                    java.util.List.of(UUID.randomUUID(), UUID.randomUUID()));
            final ArgumentCaptor<String> aggregateTypeCaptor = ArgumentCaptor.forClass(String.class);
            final ArgumentCaptor<CloudEventEnvelope> envelopeCaptor =
                    ArgumentCaptor.forClass(CloudEventEnvelope.class);

            // when
            eventPublisher.publish(event);

            // then
            verify(outboxPublisher).publish(
                    aggregateTypeCaptor.capture(), any(), any(), envelopeCaptor.capture(), any(), eq(null), eq(null));
            assertThat(aggregateTypeCaptor.getValue()).isEqualTo("Raid");
            assertThat(envelopeCaptor.getValue().type()).isEqualTo("turtle.raid.completed.v1");
        }

        @Test
        @DisplayName("publish(ParticipationAppliedEvent) — topic=PARTICIPATION_VERIFIED_V1, ce_type=turtle.participation.applied.v1")
        void publish_participationApplied_callsOutboxPublisherWithCorrectTopicAndCeType() {
            // given
            stubClock();
            stubUuid(UUID.randomUUID());
            final ParticipationAppliedEvent event = new ParticipationAppliedEvent(
                    UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                    ActorState.REGISTERED, OffsetDateTime.now());
            final ArgumentCaptor<String> topicCaptor = ArgumentCaptor.forClass(String.class);
            final ArgumentCaptor<CloudEventEnvelope> envelopeCaptor =
                    ArgumentCaptor.forClass(CloudEventEnvelope.class);

            // when
            eventPublisher.publish(event);

            // then
            verify(outboxPublisher).publish(
                    eq("Participation"), any(), topicCaptor.capture(), envelopeCaptor.capture(), any(), eq(null), eq(null));
            assertThat(topicCaptor.getValue()).isEqualTo(TurtleTopics.PARTICIPATION_VERIFIED_V1);
            assertThat(envelopeCaptor.getValue().type()).isEqualTo("turtle.participation.applied.v1");
        }

        @Test
        @DisplayName("publish(ParticipationVerifiedEvent) — topic=PARTICIPATION_VERIFIED_V1, ce_type=turtle.participation.verified.v1")
        void publish_participationVerified_callsOutboxPublisherWithCorrectTopicAndCeType() {
            // given
            stubClock();
            stubUuid(UUID.randomUUID());
            final ParticipationVerifiedEvent event = new ParticipationVerifiedEvent(
                    UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), OffsetDateTime.now());
            final ArgumentCaptor<String> topicCaptor = ArgumentCaptor.forClass(String.class);
            final ArgumentCaptor<CloudEventEnvelope> envelopeCaptor =
                    ArgumentCaptor.forClass(CloudEventEnvelope.class);

            // when
            eventPublisher.publish(event);

            // then
            verify(outboxPublisher).publish(
                    eq("Participation"), any(), topicCaptor.capture(), envelopeCaptor.capture(), any(), eq(null), eq(null));
            assertThat(topicCaptor.getValue()).isEqualTo(TurtleTopics.PARTICIPATION_VERIFIED_V1);
            assertThat(envelopeCaptor.getValue().type()).isEqualTo("turtle.participation.verified.v1");
        }

        @Test
        @DisplayName("publish(ParticipationCompletedEvent) — aggregateId=participationId, partitionKey=raidId, ce_type=turtle.participation.completed.v1")
        void publish_participationCompleted_aggregateIdIsParticipationIdAndPartitionKeyIsRaidId() {
            // given
            stubClock();
            final UUID participationId = UUID.randomUUID();
            final UUID raidId = UUID.randomUUID();
            stubUuid(UUID.randomUUID());
            final ParticipationCompletedEvent event = new ParticipationCompletedEvent(
                    participationId, raidId, UUID.randomUUID(), 100, OffsetDateTime.now());
            final ArgumentCaptor<String> aggregateIdCaptor = ArgumentCaptor.forClass(String.class);
            final ArgumentCaptor<String> partitionKeyCaptor = ArgumentCaptor.forClass(String.class);
            final ArgumentCaptor<CloudEventEnvelope> envelopeCaptor =
                    ArgumentCaptor.forClass(CloudEventEnvelope.class);

            // when
            eventPublisher.publish(event);

            // then
            verify(outboxPublisher).publish(
                    eq("Participation"), aggregateIdCaptor.capture(),
                    any(), envelopeCaptor.capture(), partitionKeyCaptor.capture(), eq(null), eq(null));
            assertThat(aggregateIdCaptor.getValue()).isEqualTo(participationId.toString());
            assertThat(partitionKeyCaptor.getValue()).isEqualTo(raidId.toString());
            assertThat(envelopeCaptor.getValue().type()).isEqualTo("turtle.participation.completed.v1");
        }

        @Test
        @DisplayName("publish(BadgeAwardedEvent) — topic=RAID_LIFECYCLE_V1, ce_type=turtle.badge.awarded.v1, aggregateId=userBadgeId, partitionKey=userId")
        void publish_badgeAwarded_correctTopicCeTypeAggregateIdAndPartitionKey() {
            // given
            stubClock();
            final UUID userBadgeId = UUID.randomUUID();
            final UUID userId = UUID.randomUUID();
            stubUuid(UUID.randomUUID());
            final BadgeAwardedEvent event = new BadgeAwardedEvent(
                    userBadgeId, userId, UUID.randomUUID(), "테스트 뱃지", OffsetDateTime.now());
            final ArgumentCaptor<String> topicCaptor = ArgumentCaptor.forClass(String.class);
            final ArgumentCaptor<CloudEventEnvelope> envelopeCaptor =
                    ArgumentCaptor.forClass(CloudEventEnvelope.class);
            final ArgumentCaptor<String> aggregateIdCaptor = ArgumentCaptor.forClass(String.class);
            final ArgumentCaptor<String> partitionKeyCaptor = ArgumentCaptor.forClass(String.class);

            // when
            eventPublisher.publish(event);

            // then
            verify(outboxPublisher).publish(
                    eq("Badge"), aggregateIdCaptor.capture(),
                    topicCaptor.capture(), envelopeCaptor.capture(),
                    partitionKeyCaptor.capture(), eq(null), eq(null));
            assertThat(aggregateIdCaptor.getValue()).isEqualTo(userBadgeId.toString());
            assertThat(partitionKeyCaptor.getValue()).isEqualTo(userId.toString());
            assertThat(topicCaptor.getValue()).isEqualTo(TurtleTopics.RAID_LIFECYCLE_V1);
            assertThat(envelopeCaptor.getValue().type()).isEqualTo("turtle.badge.awarded.v1");
        }
    }

    // ─── Negative Tests ────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: null 입력 검증")
    class NegativeTests {

        @Test
        @DisplayName("publish(RaidCreatedEvent) — null 이면 NullPointerException 을 던진다")
        void publish_nullRaidCreatedEvent_throwsNpe() {
            org.junit.jupiter.api.Assertions.assertThrows(
                    NullPointerException.class,
                    () -> eventPublisher.publish((RaidCreatedEvent) null)
            );
        }

        @Test
        @DisplayName("publish(RaidActivatedEvent) — null 이면 NullPointerException 을 던진다")
        void publish_nullRaidActivatedEvent_throwsNpe() {
            org.junit.jupiter.api.Assertions.assertThrows(
                    NullPointerException.class,
                    () -> eventPublisher.publish((RaidActivatedEvent) null)
            );
        }

        @Test
        @DisplayName("publish(RaidCompletedEvent) — null 이면 NullPointerException 을 던진다")
        void publish_nullRaidCompletedEvent_throwsNpe() {
            org.junit.jupiter.api.Assertions.assertThrows(
                    NullPointerException.class,
                    () -> eventPublisher.publish((RaidCompletedEvent) null)
            );
        }

        @Test
        @DisplayName("publish(ParticipationAppliedEvent) — null 이면 NullPointerException 을 던진다")
        void publish_nullParticipationAppliedEvent_throwsNpe() {
            org.junit.jupiter.api.Assertions.assertThrows(
                    NullPointerException.class,
                    () -> eventPublisher.publish((ParticipationAppliedEvent) null)
            );
        }

        @Test
        @DisplayName("publish(ParticipationVerifiedEvent) — null 이면 NullPointerException 을 던진다")
        void publish_nullParticipationVerifiedEvent_throwsNpe() {
            org.junit.jupiter.api.Assertions.assertThrows(
                    NullPointerException.class,
                    () -> eventPublisher.publish((ParticipationVerifiedEvent) null)
            );
        }

        @Test
        @DisplayName("publish(ParticipationCompletedEvent) — null 이면 NullPointerException 을 던진다")
        void publish_nullParticipationCompletedEvent_throwsNpe() {
            org.junit.jupiter.api.Assertions.assertThrows(
                    NullPointerException.class,
                    () -> eventPublisher.publish((ParticipationCompletedEvent) null)
            );
        }

        @Test
        @DisplayName("publish(BadgeAwardedEvent) — null 이면 NullPointerException 을 던진다")
        void publish_nullBadgeAwardedEvent_throwsNpe() {
            org.junit.jupiter.api.Assertions.assertThrows(
                    NullPointerException.class,
                    () -> eventPublisher.publish((BadgeAwardedEvent) null)
            );
        }
    }
}
