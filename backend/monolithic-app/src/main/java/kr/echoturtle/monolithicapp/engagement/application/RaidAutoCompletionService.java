package kr.echoturtle.monolithicapp.engagement.application;

import kr.echoturtle.monolithicapp.engagement.domain.ActorState;
import kr.echoturtle.monolithicapp.engagement.domain.Participation;
import kr.echoturtle.monolithicapp.engagement.domain.ParticipationStatus;
import kr.echoturtle.monolithicapp.engagement.domain.Raid;
import kr.echoturtle.monolithicapp.engagement.domain.RaidStatus;
import kr.echoturtle.monolithicapp.engagement.event.RaidCompletedEvent;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.ParticipationRepository;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.RaidRepository;
import kr.echoturtle.monolithicapp.notification.application.port.NotificationProducerPort;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class RaidAutoCompletionService {

    private final RaidRepository raidRepository;
    private final ParticipationRepository participationRepository;
    private final ApplicationEventPublisher events;
    private final NotificationProducerPort notificationProducerPort;
    private final MeterRegistry meterRegistry;
    private final Clock systemClock;

    /**
     * @return 실제로 완료 처리됐으면 {@code true}, 이미 완료됐거나 조건 미충족이면 {@code false}
     */
    @Transactional
    public boolean completeExpiredActiveRaid(final UUID raidId) {
        if (raidId == null) {
            return false;
        }
        final Raid raid = this.raidRepository.findByIdForUpdate(raidId).orElse(null);
        if (raid == null || raid.getStatus() != RaidStatus.ACTIVE) {
            return false;
        }

        final OffsetDateTime effectiveEndAt = raid.getEndAt();
        if (effectiveEndAt == null || OffsetDateTime.now(this.systemClock).isBefore(effectiveEndAt)) {
            return false;
        }

        raid.complete(effectiveEndAt);
        raid.clearActiveQrToken();

        final List<Participation> verifiedParticipants = this.participationRepository
                .findByRaidIdAndStatusAndActorStateAtCreation(
                        raidId,
                        ParticipationStatus.VERIFIED,
                        ActorState.REGISTERED
                );
        final List<UUID> verifiedParticipantUserIds = verifiedParticipants.stream()
                .map(Participation::getUserId)
                .toList();
        this.events.publishEvent(new RaidCompletedEvent(raidId, effectiveEndAt, verifiedParticipantUserIds));
        this.meterRegistry.counter("engagement.raid.auto_completion.service.completed").increment();
        log.info("만료된 ACTIVE 레이드 자동 완료 — raidId={}, notifiedParticipants={}",
                raidId, verifiedParticipantUserIds.size());
        return true;
    }
    @Transactional
    public boolean cancelExpiredScheduledRaid(final UUID raidId) {
        if (raidId == null) {
            return false;
        }
        final Raid raid = this.raidRepository.findByIdForUpdate(raidId).orElse(null);
        if (raid == null || raid.getStatus() != RaidStatus.SCHEDULED) {
            return false;
        }

        final OffsetDateTime effectiveEndAt = raid.getEndAt();
        if (effectiveEndAt == null || OffsetDateTime.now(this.systemClock).isBefore(effectiveEndAt)) {
            return false;
        }

        raid.cancel(effectiveEndAt);

        final List<Participation> participantsToNotify = this.participationRepository.findByRaidIdAndStatusIn(
                raidId,
                List.of(ParticipationStatus.APPLIED, ParticipationStatus.VERIFIED)
        );
        for (final Participation participation : participantsToNotify) {
            this.notificationProducerPort.createRaidCancelled(raidId, participation.getUserId());
        }
        this.meterRegistry.counter("engagement.raid.auto_completion.service.cancelled_scheduled").increment();
        log.info("expired SCHEDULED raid auto cancelled: raidId={}, notifiedParticipants={}",
                raidId, participantsToNotify.size());
        return true;
    }
}
