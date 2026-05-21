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
import kr.echoturtle.engagement.application.event.RaidCancelledEvent;
import kr.echoturtle.engagement.application.event.RaidCompletedEvent;
import kr.echoturtle.engagement.application.event.RaidCreatedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Objects;

/**
 * Engagement 도메인 이벤트를 Outbox 테이블에 저장하는 발행자.
 *
 * <p>도메인 이벤트 객체를 받아 CloudEvents 1.0 봉투({@link CloudEventEnvelope})로 래핑하고,
 * {@link OutboxPublisher}를 통해 {@code outbox_events} 테이블에 원자적으로 저장한다.
 * Kafka 직접 발행은 수행하지 않으며, {@link kr.echoturtle.common.event.PollingOutboxRelay}가
 * 별도 스케줄링 사이클에서 처리한다.</p>
 *
 * <p><b>트랜잭션 계약</b>: 호출자 (Service)의 쓰기 트랜잭션 안에서 호출되어야 한다.
 * {@link OutboxPublisher}의 {@code MANDATORY} 전파 전략에 의해 호출자 트랜잭션이 없으면
 * {@link org.springframework.transaction.IllegalTransactionStateException}이 발생한다.</p>
 *
 * <p><b>aggregateId / partitionKey 분리</b>:
 * <ul>
 *   <li>Raid* events — aggregateId = raidId, partitionKey = raidId</li>
 *   <li>Participation* events — aggregateId = participationId, partitionKey = raidId
 *       (참여는 레이드 단위 파티션으로 순서 보장)</li>
 *   <li>BadgeAwardedEvent — aggregateId = userBadgeId, partitionKey = userId</li>
 * </ul>
 * </p>
 *
 * <p><b>topic / ce_type 매핑</b>:
 * <ul>
 *   <li>RaidCreatedEvent — topic: {@link TurtleTopics#RAID_LIFECYCLE_V1}, ce_type: {@code turtle.raid.created.v1}</li>
 *   <li>RaidActivatedEvent — topic: {@link TurtleTopics#RAID_LIFECYCLE_V1}, ce_type: {@code turtle.raid.activated.v1}</li>
 *   <li>RaidCompletedEvent — topic: {@link TurtleTopics#RAID_LIFECYCLE_V1}, ce_type: {@code turtle.raid.completed.v1}</li>
 *   <li>RaidCancelledEvent — topic: {@link TurtleTopics#RAID_LIFECYCLE_V1}, ce_type: {@code turtle.raid.cancelled.v1}</li>
 *   <li>ParticipationAppliedEvent — topic: {@link TurtleTopics#PARTICIPATION_VERIFIED_V1}, ce_type: {@code turtle.participation.applied.v1}</li>
 *   <li>ParticipationVerifiedEvent — topic: {@link TurtleTopics#PARTICIPATION_VERIFIED_V1}, ce_type: {@code turtle.participation.verified.v1}</li>
 *   <li>ParticipationCompletedEvent — topic: {@link TurtleTopics#PARTICIPATION_VERIFIED_V1}, ce_type: {@code turtle.participation.completed.v1}</li>
 *   <li>BadgeAwardedEvent — topic: {@link TurtleTopics#RAID_LIFECYCLE_V1} (임시), ce_type: {@code turtle.badge.awarded.v1}</li>
 * </ul>
 * topic 과 ce_type 이 분리되어 consumer 는 같은 토픽 안에서 ce_type 으로 이벤트를 분기할 수 있다.</p>
 *
 * @since 2026-05-11
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class EngagementEventPublisher {

    private static final String SOURCE = "/turtle/engagement-service";

    private static final String CE_TYPE_RAID_CREATED              = "turtle.raid.created.v1";
    private static final String CE_TYPE_RAID_ACTIVATED            = "turtle.raid.activated.v1";
    private static final String CE_TYPE_RAID_COMPLETED            = "turtle.raid.completed.v1";
    private static final String CE_TYPE_RAID_CANCELLED            = "turtle.raid.cancelled.v1";
    private static final String CE_TYPE_PARTICIPATION_APPLIED     = "turtle.participation.applied.v1";
    private static final String CE_TYPE_PARTICIPATION_VERIFIED    = "turtle.participation.verified.v1";
    private static final String CE_TYPE_PARTICIPATION_COMPLETED   = "turtle.participation.completed.v1";
    private static final String CE_TYPE_BADGE_AWARDED             = "turtle.badge.awarded.v1";

    private final OutboxPublisher outboxPublisher;
    private final UuidV7Generator uuidV7Generator;
    private final Clock systemClock;

    /**
     * 레이드 생성 이벤트를 Outbox 에 저장한다.
     *
     * @param event 레이드 생성 도메인 이벤트
     * @throws org.springframework.transaction.IllegalTransactionStateException 호출자 트랜잭션이 없는 경우
     * @since 2026-05-11
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void publish(final RaidCreatedEvent event) {
        Objects.requireNonNull(event, "event must not be null");
        this.doPublish(
                TurtleTopics.RAID_LIFECYCLE_V1,
                CE_TYPE_RAID_CREATED,
                event.raidId().toString(),
                event.raidId().toString(),
                event);
        log.debug("RaidCreatedEvent Outbox 저장 — raidId={}", event.raidId());
    }

    /**
     * 레이드 활성화 이벤트를 Outbox 에 저장한다.
     *
     * @param event 레이드 활성화 도메인 이벤트
     * @throws org.springframework.transaction.IllegalTransactionStateException 호출자 트랜잭션이 없는 경우
     * @since 2026-05-11
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void publish(final RaidActivatedEvent event) {
        Objects.requireNonNull(event, "event must not be null");
        this.doPublish(
                TurtleTopics.RAID_LIFECYCLE_V1,
                CE_TYPE_RAID_ACTIVATED,
                event.raidId().toString(),
                event.raidId().toString(),
                event);
        log.debug("RaidActivatedEvent Outbox 저장 — raidId={}", event.raidId());
    }

    /**
     * 레이드 완료 이벤트를 Outbox 에 저장한다.
     *
     * @param event 레이드 완료 도메인 이벤트
     * @throws org.springframework.transaction.IllegalTransactionStateException 호출자 트랜잭션이 없는 경우
     * @since 2026-05-11
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void publish(final RaidCompletedEvent event) {
        Objects.requireNonNull(event, "event must not be null");
        this.doPublish(
                TurtleTopics.RAID_LIFECYCLE_V1,
                CE_TYPE_RAID_COMPLETED,
                event.raidId().toString(),
                event.raidId().toString(),
                event);
        log.debug("RaidCompletedEvent Outbox 저장 — raidId={}", event.raidId());
    }

    /**
     * 참여 신청 이벤트를 Outbox 에 저장한다.
     *
     * @param event 참여 신청 도메인 이벤트
     * @throws org.springframework.transaction.IllegalTransactionStateException 호출자 트랜잭션이 없는 경우
     * @since 2026-05-11
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void publish(final ParticipationAppliedEvent event) {
        Objects.requireNonNull(event, "event must not be null");
        this.doPublish(
                TurtleTopics.PARTICIPATION_VERIFIED_V1,
                CE_TYPE_PARTICIPATION_APPLIED,
                event.participationId().toString(),
                event.raidId().toString(),
                event);
        log.debug("ParticipationAppliedEvent Outbox 저장 — participationId={}", event.participationId());
    }

    /**
     * 참여 인증 이벤트를 Outbox 에 저장한다.
     *
     * @param event 참여 인증 도메인 이벤트
     * @throws org.springframework.transaction.IllegalTransactionStateException 호출자 트랜잭션이 없는 경우
     * @since 2026-05-11
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void publish(final ParticipationVerifiedEvent event) {
        Objects.requireNonNull(event, "event must not be null");
        this.doPublish(
                TurtleTopics.PARTICIPATION_VERIFIED_V1,
                CE_TYPE_PARTICIPATION_VERIFIED,
                event.participationId().toString(),
                event.raidId().toString(),
                event);
        log.debug("ParticipationVerifiedEvent Outbox 저장 — participationId={}", event.participationId());
    }

    /**
     * 참여 완료 이벤트를 Outbox 에 저장한다.
     *
     * @param event 참여 완료 도메인 이벤트
     * @throws org.springframework.transaction.IllegalTransactionStateException 호출자 트랜잭션이 없는 경우
     * @since 2026-05-11
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void publish(final ParticipationCompletedEvent event) {
        Objects.requireNonNull(event, "event must not be null");
        this.doPublish(
                TurtleTopics.PARTICIPATION_VERIFIED_V1,
                CE_TYPE_PARTICIPATION_COMPLETED,
                event.participationId().toString(),
                event.raidId().toString(),
                event);
        log.debug("ParticipationCompletedEvent Outbox 저장 — participationId={}", event.participationId());
    }

    /**
     * 레이드 취소 이벤트를 Outbox 에 저장한다.
     *
     * <p>자동 취소(SCHEDULED 만료) 와 수동 취소 모두 이 메서드를 사용한다.</p>
     *
     * @param event 레이드 취소 도메인 이벤트
     * @throws org.springframework.transaction.IllegalTransactionStateException 호출자 트랜잭션이 없는 경우
     * @since 2026-05-11
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void publish(final RaidCancelledEvent event) {
        Objects.requireNonNull(event, "event must not be null");
        this.doPublish(
                TurtleTopics.RAID_LIFECYCLE_V1,
                CE_TYPE_RAID_CANCELLED,
                event.raidId().toString(),
                event.raidId().toString(),
                event);
        log.debug("RaidCancelledEvent Outbox 저장 — raidId={}, participants={}",
                event.raidId(), event.participantUserIds().size());
    }

    /**
     * 뱃지 수여 이벤트를 Outbox 에 저장한다.
     *
     * <p><b>토픽 임시 매핑</b>: {@link TurtleTopics#RAID_LIFECYCLE_V1} 토픽으로 임시 매핑한다.
     * 뱃지 도메인 의미 분리를 위한 {@code BADGE_AWARDED_V1} 토픽 신설 및
     * downstream consumer 갱신은 별도 MR 에서 처리할 예정이다.</p>
     *
     * @param event 뱃지 수여 도메인 이벤트
     * @throws org.springframework.transaction.IllegalTransactionStateException 호출자 트랜잭션이 없는 경우
     * @since 2026-05-11
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void publish(final BadgeAwardedEvent event) {
        Objects.requireNonNull(event, "event must not be null");
        this.doPublish(
                TurtleTopics.RAID_LIFECYCLE_V1,
                CE_TYPE_BADGE_AWARDED,
                event.userBadgeId().toString(),
                event.userId().toString(),
                event);
        log.debug("BadgeAwardedEvent Outbox 저장 — userBadgeId={}, userId={}", event.userBadgeId(), event.userId());
    }

    private void doPublish(
            final String topic,
            final String eventType,
            final String aggregateId,
            final String partitionKey,
            final Object payload) {
        final CloudEventEnvelope envelope = CloudEventEnvelope.of(
                this.uuidV7Generator.next().toString(),
                SOURCE,
                eventType,
                OffsetDateTime.now(this.systemClock),
                payload
        );
        this.outboxPublisher.publish(
                aggregateTypeFor(payload),
                aggregateId,
                topic,
                envelope,
                partitionKey,
                null,
                null
        );
    }

    private static String aggregateTypeFor(final Object event) {
        return switch (event) {
            case RaidCreatedEvent ignored -> "Raid";
            case RaidActivatedEvent ignored -> "Raid";
            case RaidCompletedEvent ignored -> "Raid";
            case RaidCancelledEvent ignored -> "Raid";
            case ParticipationAppliedEvent ignored -> "Participation";
            case ParticipationVerifiedEvent ignored -> "Participation";
            case ParticipationCompletedEvent ignored -> "Participation";
            case BadgeAwardedEvent ignored -> "Badge";
            default -> event.getClass().getSimpleName();
        };
    }
}
