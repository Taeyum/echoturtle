package kr.echoturtle.monolithicapp.engagement.application;

import kr.echoturtle.monolithicapp.engagement.domain.ActorState;
import kr.echoturtle.monolithicapp.engagement.domain.Participation;
import kr.echoturtle.monolithicapp.engagement.domain.ParticipationStatus;
import kr.echoturtle.monolithicapp.engagement.domain.RaidStatus;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.ParticipationRepository;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.RaidRepository;
import kr.echoturtle.monolithicapp.notification.application.port.NotificationProducerPort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class RaidStartReminderService {

    private static final int CHUNK_SIZE = 100;
    private static final List<Integer> REMINDER_HOURS = List.of(24, 3, 1);

    private final RaidRepository raidRepository;
    private final ParticipationRepository participationRepository;
    private final NotificationProducerPort notificationProducerPort;

    @Transactional
    public long sendDueReminders(final OffsetDateTime now) {
        long sentCount = 0L;

        for (final int reminderHours : REMINDER_HOURS) {
            sentCount += this.sendDueReminders(now, reminderHours);
        }

        return sentCount;
    }

    @Transactional
    public long sendDueReminders(final OffsetDateTime now, final int reminderHours) {
        long sentCount = 0L;
        int page = 0;
        final OffsetDateTime from = now.plusHours(reminderHours).minusMinutes(1);
        final OffsetDateTime to = now.plusHours(reminderHours).plusMinutes(1);

        while (true) {
            final List<UUID> dueRaidIds = this.raidRepository.findScheduledRaidIdsByStatusAndScheduledAtBetween(
                    RaidStatus.SCHEDULED,
                    from,
                    to,
                    PageRequest.of(page, CHUNK_SIZE)
            );
            if (dueRaidIds.isEmpty()) {
                return sentCount;
            }

            for (final UUID raidId : dueRaidIds) {
                sentCount += this.notifyAppliedRegisteredParticipants(raidId, reminderHours);
            }

            if (dueRaidIds.size() < CHUNK_SIZE) {
                return sentCount;
            }
            page++;
        }
    }

    private long notifyAppliedRegisteredParticipants(final UUID raidId, final int reminderHours) {
        long sentCount = 0L;
        final List<Participation> participants = this.participationRepository.findByRaidIdAndStatusIn(
                raidId,
                List.of(ParticipationStatus.APPLIED)
        );
        for (final Participation participation : participants) {
            if (participation.getActorStateAtCreation() != ActorState.REGISTERED) {
                continue;
            }
            this.notificationProducerPort.createRaidStartReminder(raidId, participation.getUserId(), reminderHours);
            sentCount++;
        }
        log.info("raid start reminder processed: raidId={}, reminderHours={}, notifiedParticipants={}",
                raidId, reminderHours, sentCount);
        return sentCount;
    }
}
