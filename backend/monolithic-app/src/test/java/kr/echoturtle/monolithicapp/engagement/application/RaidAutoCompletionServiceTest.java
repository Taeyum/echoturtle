package kr.echoturtle.monolithicapp.engagement.application;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import kr.echoturtle.monolithicapp.engagement.domain.ActorState;
import kr.echoturtle.monolithicapp.engagement.domain.Participation;
import kr.echoturtle.monolithicapp.engagement.domain.ParticipationStatus;
import kr.echoturtle.monolithicapp.engagement.domain.Raid;
import kr.echoturtle.monolithicapp.engagement.domain.RaidStatus;
import kr.echoturtle.monolithicapp.engagement.domain.RaidType;
import kr.echoturtle.monolithicapp.engagement.event.RaidCompletedEvent;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.ParticipationRepository;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.RaidRepository;
import kr.echoturtle.monolithicapp.notification.application.port.NotificationProducerPort;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

@ExtendWith(MockitoExtension.class)
class RaidAutoCompletionServiceTest {

    private static final String COMPLETED_COUNTER = "engagement.raid.auto_completion.service.completed";
    private static final String CANCELLED_SCHEDULED_COUNTER =
            "engagement.raid.auto_completion.service.cancelled_scheduled";

    @Mock
    private RaidRepository raidRepository;

    @Mock
    private ParticipationRepository participationRepository;

    @Mock
    private ApplicationEventPublisher events;

    @Mock
    private NotificationProducerPort notificationProducerPort;

    @Test
    void completeExpiredActiveRaid_publishesEventWithRecipientsAndIncrementsMetric() {
        final UUID raidId = UUID.randomUUID();
        final UUID participantUserId = UUID.randomUUID();
        final Clock clock = Clock.fixed(Instant.parse("2026-05-06T01:00:00Z"), ZoneOffset.UTC);
        final SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
        final RaidAutoCompletionService service = new RaidAutoCompletionService(
                this.raidRepository,
                this.participationRepository,
                this.events,
                this.notificationProducerPort,
                meterRegistry,
                clock
        );
        final Raid raid = Raid.builder()
                .id(raidId)
                .raidType(RaidType.CITIZEN)
                .creatorId(UUID.randomUUID())
                .status(RaidStatus.ACTIVE)
                .title("cleanup")
                .scheduledAt(OffsetDateTime.parse("2026-05-06T00:00:00Z"))
                .endAt(OffsetDateTime.parse("2026-05-06T00:30:00Z"))
                .build();
        final Participation participation = Participation.builder()
                .id(UUID.randomUUID())
                .raidId(raidId)
                .userId(participantUserId)
                .actorStateAtCreation(ActorState.REGISTERED)
                .build();
        participation.markVerified("qr", OffsetDateTime.parse("2026-05-06T00:10:00Z"));
        given(this.raidRepository.findByIdForUpdate(raidId)).willReturn(Optional.of(raid));
        given(this.participationRepository.findByRaidIdAndStatusAndActorStateAtCreation(
                raidId,
                ParticipationStatus.VERIFIED,
                ActorState.REGISTERED
        )).willReturn(List.of(participation));

        final boolean completed = service.completeExpiredActiveRaid(raidId);

        assertThat(completed).isTrue();
        assertThat(raid.getStatus()).isEqualTo(RaidStatus.COMPLETED);
        final ArgumentCaptor<RaidCompletedEvent> eventCaptor = ArgumentCaptor.forClass(RaidCompletedEvent.class);
        then(this.events).should().publishEvent(eventCaptor.capture());
        assertThat(eventCaptor.getValue().verifiedParticipantUserIds()).containsExactly(participantUserId);
        assertThat(meterRegistry.counter(COMPLETED_COUNTER).count()).isEqualTo(1.0);
    }

    @Test
    void cancelExpiredScheduledRaid_cancelsRaidAndNotifiesParticipants() {
        final UUID raidId = UUID.randomUUID();
        final UUID participantUserId = UUID.randomUUID();
        final Clock clock = Clock.fixed(Instant.parse("2026-05-06T02:00:00Z"), ZoneOffset.UTC);
        final SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
        final RaidAutoCompletionService service = new RaidAutoCompletionService(
                this.raidRepository,
                this.participationRepository,
                this.events,
                this.notificationProducerPort,
                meterRegistry,
                clock
        );
        final Raid raid = Raid.builder()
                .id(raidId)
                .raidType(RaidType.CITIZEN)
                .creatorId(UUID.randomUUID())
                .status(RaidStatus.SCHEDULED)
                .title("cleanup")
                .scheduledAt(OffsetDateTime.parse("2026-05-06T00:00:00Z"))
                .endAt(OffsetDateTime.parse("2026-05-06T01:00:00Z"))
                .build();
        final Participation participation = Participation.builder()
                .id(UUID.randomUUID())
                .raidId(raidId)
                .userId(participantUserId)
                .actorStateAtCreation(ActorState.REGISTERED)
                .build();
        given(this.raidRepository.findByIdForUpdate(raidId)).willReturn(Optional.of(raid));
        given(this.participationRepository.findByRaidIdAndStatusIn(
                raidId,
                List.of(ParticipationStatus.APPLIED, ParticipationStatus.VERIFIED)
        )).willReturn(List.of(participation));

        final boolean cancelled = service.cancelExpiredScheduledRaid(raidId);

        assertThat(cancelled).isTrue();
        assertThat(raid.getStatus()).isEqualTo(RaidStatus.CANCELLED);
        then(this.notificationProducerPort).should().createRaidCancelled(raidId, participantUserId);
        assertThat(meterRegistry.counter(CANCELLED_SCHEDULED_COUNTER).count()).isEqualTo(1.0);
    }
}
