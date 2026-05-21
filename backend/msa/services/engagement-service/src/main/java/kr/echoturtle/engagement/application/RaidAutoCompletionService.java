package kr.echoturtle.engagement.application;

import io.micrometer.core.instrument.MeterRegistry;
import kr.echoturtle.engagement.application.event.RaidCancelledEvent;
import kr.echoturtle.engagement.application.event.RaidCompletedEvent;
import kr.echoturtle.engagement.domain.EngagementParticipation;
import kr.echoturtle.engagement.domain.ParticipationStatus;
import kr.echoturtle.engagement.domain.Raid;
import kr.echoturtle.engagement.domain.RaidStatus;
import kr.echoturtle.engagement.infrastructure.persistence.EngagementParticipationRepository;
import kr.echoturtle.engagement.infrastructure.persistence.RaidRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * 만료된 레이드를 자동 취소/완료 처리하는 서비스.
 *
 * <p>스케줄러({@code RaidAutoCompletionScheduler})에서 chunk 단위로 호출한다.
 * 각 호출은 독립 트랜잭션 내에서 단일 레이드를 처리하므로 한 레이드 실패가
 * 다른 레이드 처리에 영향을 주지 않는다.</p>
 *
 * <p><b>트랜잭션 전략</b>: {@link #cancelExpiredScheduledRaid} 는 쓰기 트랜잭션 안에서
 * Pessimistic Write Lock 을 획득하고 상태를 전이한 후 Outbox 에 이벤트를 저장한다.
 * {@link EngagementEventPublisher} 의 {@code MANDATORY} 전파 전략으로 원자성을 보장한다.</p>
 *
 * @since 2026-05-11
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RaidAutoCompletionService {

    private static final List<ParticipationStatus> CANCEL_TARGET_STATUSES =
            List.of(ParticipationStatus.APPLIED, ParticipationStatus.VERIFIED);

    private static final List<ParticipationStatus> COMPLETION_NOTIFY_STATUSES =
            List.of(ParticipationStatus.APPLIED, ParticipationStatus.VERIFIED);

    private final RaidRepository raidRepository;
    private final EngagementParticipationRepository participationRepository;
    private final EngagementEventPublisher eventPublisher;
    private final ApplicationEventPublisher applicationEventPublisher;
    private final MeterRegistry meterRegistry;
    private final Clock systemClock;

    /**
     * 만료된 SCHEDULED 레이드를 자동 취소 처리한다.
     *
     * <p>Pessimistic Write Lock 획득 후 상태를 재검증하여 동시 취소를 방지한다.
     * 취소 완료 후 {@code RaidCancelledEvent} 를 Outbox 에 원자적으로 저장한다.</p>
     *
     * @param raidId 처리할 레이드 ID
     * @return 실제로 취소 처리됐으면 {@code true}, 이미 취소됐거나 조건 미충족이면 {@code false}
     * @since 2026-05-11
     */
    @Transactional
    public boolean cancelExpiredScheduledRaid(final UUID raidId) {
        if (raidId == null) {
            return false;
        }
        final Raid raid = this.raidRepository.findByIdForScheduledUpdate(raidId).orElse(null);
        if (raid == null || raid.getStatus() != RaidStatus.SCHEDULED) {
            return false;
        }

        final OffsetDateTime effectiveEndAt = raid.getEndAt();
        if (effectiveEndAt == null || OffsetDateTime.now(this.systemClock).isBefore(effectiveEndAt)) {
            return false;
        }

        raid.cancel(effectiveEndAt);

        final List<EngagementParticipation> participantsToNotify =
                this.participationRepository.findByRaidIdAndStatusIn(raidId, CANCEL_TARGET_STATUSES);
        final List<UUID> participantUserIds = participantsToNotify.stream()
                .map(EngagementParticipation::getUserId)
                .toList();

        this.eventPublisher.publish(new RaidCancelledEvent(raidId, raid.getRaidType(), effectiveEndAt, participantUserIds));
        this.meterRegistry.counter("engagement.raid.auto_completion.service.cancelled_scheduled").increment();
        log.info("만료된 SCHEDULED 레이드 자동 취소 — raidId={}, participantCount={}",
                raidId, participantUserIds.size());
        return true;
    }

    /**
     * 만료된 ACTIVE 레이드를 자동 완료 처리한다 — ACTIVE → COMPLETED 상태 전이.
     *
     * <p>Pessimistic Write Lock 획득 후 상태를 재검증하여 동시 완료를 방지한다.
     * 활성 QR 토큰을 함께 무효화하고, 종료 후 알림 fan-out 대상자
     * (APPLIED/VERIFIED 참여자) 를 모아 {@link RaidCompletedEvent} 를 두 채널로 발행한다.</p>
     *
     * <ul>
     *   <li>{@link EngagementEventPublisher#publish}: Outbox 에 저장되어
     *       {@code turtle.raid.lifecycle.v1} 토픽으로 cross-service fan-out (user-service 알림 등)</li>
     *   <li>{@link ApplicationEventPublisher#publishEvent}: same-service 내부 정산용
     *       Spring event — {@link RewardSettlementService} 가 AFTER_COMMIT 으로 수신하여
     *       주최자 보너스 정산을 trigger 한다</li>
     * </ul>
     *
     * <p>두 채널은 의도가 다르므로 같은 record 가 두 번 발행되더라도 정합이다.
     * {@code common-archunit-rules} 의 {@code NoSelfConsume} 정책상 same-service
     * 내부 후속 처리는 Kafka self-consume 대신 Spring event 채널을 사용한다.</p>
     *
     * @param raidId 처리할 레이드 ID
     * @return 실제로 완료 처리됐으면 {@code true}, 이미 완료됐거나 조건 미충족이면 {@code false}
     * @since 2026-05-20
     */
    @Transactional
    public boolean completeExpiredActiveRaid(final UUID raidId) {
        if (raidId == null) {
            return false;
        }
        final Raid raid = this.raidRepository.findByIdForActiveUpdate(raidId).orElse(null);
        if (raid == null || raid.getStatus() != RaidStatus.ACTIVE) {
            return false;
        }

        final OffsetDateTime effectiveEndAt = raid.getEndAt();
        if (effectiveEndAt == null || OffsetDateTime.now(this.systemClock).isBefore(effectiveEndAt)) {
            return false;
        }

        raid.complete(effectiveEndAt);
        raid.clearActiveQrToken();

        final List<UUID> participantUserIds = this.participationRepository
                .findByRaidIdAndStatusIn(raidId, COMPLETION_NOTIFY_STATUSES)
                .stream()
                .map(EngagementParticipation::getUserId)
                .toList();

        final RaidCompletedEvent event = new RaidCompletedEvent(
                raidId, raid.getRaidType(), effectiveEndAt, participantUserIds);
        this.eventPublisher.publish(event);
        this.applicationEventPublisher.publishEvent(event);
        this.meterRegistry.counter("engagement.raid.auto_completion.service.completed").increment();
        log.info("만료된 ACTIVE 레이드 자동 완료 — raidId={}, participantCount={}",
                raidId, participantUserIds.size());
        return true;
    }
}
