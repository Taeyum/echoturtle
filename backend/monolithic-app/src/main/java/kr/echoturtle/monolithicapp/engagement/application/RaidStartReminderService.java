package kr.echoturtle.monolithicapp.engagement.application;

import kr.echoturtle.monolithicapp.engagement.domain.ActorState;
import kr.echoturtle.monolithicapp.engagement.domain.Participation;
import kr.echoturtle.monolithicapp.engagement.domain.ParticipationStatus;
import kr.echoturtle.monolithicapp.engagement.domain.RaidStatus;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.ParticipationRepository;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.RaidRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * 레이드 시작 리마인더 서비스 — 예약된 레이드의 시작 전 알림 발송을 조율한다.
 *
 * <p>알림 발송은 트랜잭션 커밋 이후 {@link RaidStartReminderSender}에 위임하여
 * 알림 실패가 DB 상태를 롤백시키지 않는다.</p>
 * <p>self-invocation 을 배제하기 위해 overloaded 메서드를 {@code reminderHours} 파라미터를 받는 단일 메서드로 통합한다.</p>
 *
 * @since 2026-04-23
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RaidStartReminderService {

    private static final int CHUNK_SIZE = 100;
    private static final List<Integer> REMINDER_HOURS = List.of(24, 3, 1);

    private final RaidRepository raidRepository;
    private final ParticipationRepository participationRepository;
    private final RaidStartReminderSender raidStartReminderSender;

    /**
     * 현재 시각 기준으로 모든 리마인더 구간의 알림 발송을 처리한다.
     *
     * <p>24시간, 3시간, 1시간 전 구간을 순차 처리한다.
     * 각 구간은 {@link #sendDueRemindersByHours}에 위임한다.</p>
     *
     * @param now 현재 기준 시각
     * @return 발송한 알림 총 건수
     * @since 2026-04-23
     */
    public long sendDueReminders(final OffsetDateTime now) {
        long sentCount = 0L;
        for (final int reminderHours : REMINDER_HOURS) {
            sentCount += this.sendDueRemindersByHours(now, reminderHours);
        }
        return sentCount;
    }

    /**
     * 특정 리마인더 구간에 해당하는 예약 레이드의 참여자에게 알림을 발송한다.
     *
     * <p>CHUNK_SIZE 단위로 레이드를 페이징하여 처리한다.
     * 알림 발송은 {@link RaidStartReminderSender#send}에 위임한다.</p>
     *
     * @param now          현재 기준 시각
     * @param reminderHours 리마인더 구간 (시간 단위, 예: 24, 3, 1)
     * @return 발송한 알림 건수
     * @since 2026-04-23
     */
    @Transactional(readOnly = true)
    public long sendDueRemindersByHours(final OffsetDateTime now, final int reminderHours) {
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
                sentCount += this.sendToRegisteredParticipants(raidId, reminderHours);
            }

            if (dueRaidIds.size() < CHUNK_SIZE) {
                return sentCount;
            }
            page++;
        }
    }

    private long sendToRegisteredParticipants(final UUID raidId, final int reminderHours) {
        final List<Participation> participants = this.participationRepository.findByRaidIdAndStatusIn(
                raidId,
                List.of(ParticipationStatus.APPLIED)
        );
        long sentCount = 0L;
        for (final Participation participation : participants) {
            if (participation.getActorStateAtCreation() != ActorState.REGISTERED) {
                continue;
            }
            try {
                this.raidStartReminderSender.send(raidId, participation.getUserId(), reminderHours);
                sentCount++;
            } catch (RuntimeException e) {
                log.warn("raid start reminder failed: raidId={}, userId={}, reminderHours={}",
                        raidId, participation.getUserId(), reminderHours, e);
            }
        }
        log.info("raid start reminder processed: raidId={}, reminderHours={}, notifiedParticipants={}",
                raidId, reminderHours, sentCount);
        return sentCount;
    }
}
