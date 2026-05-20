package kr.echoturtle.engagement.integration;

import kr.echoturtle.common.event.OutboxEntity;
import kr.echoturtle.common.event.OutboxRepository;
import kr.echoturtle.common.event.TurtleTopics;
import kr.echoturtle.engagement.application.ParticipationService;
import kr.echoturtle.engagement.application.RaidService;
import kr.echoturtle.engagement.application.dto.HostQrSessionResponse;
import kr.echoturtle.engagement.domain.ActorState;
import kr.echoturtle.engagement.domain.EngagementParticipation;
import kr.echoturtle.engagement.domain.Raid;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 참여 플로우 통합 테스트.
 *
 * <p>레이드 생성 → 참여 신청 → QR 인증 → Outbox 이벤트 발행 검증을 수행한다.</p>
 *
 * <p>doPublish aggregateId/partitionKey 분리 이후 Participation 이벤트의
 * {@code aggregateId} 는 participationId, {@code partitionKey} 는 raidId 다.
 * Outbox 필터는 {@code aggregateType = "Participation"} 기준으로 수행한다.</p>
 *
 * @since 2026-05-11
 */
@Tag("integration")
@DisplayName("Participation flow 통합 테스트")
class ParticipationFlowIntegrationTest extends EngagementIntegrationTestBase {

    @Autowired
    private RaidService raidService;

    @Autowired
    private ParticipationService participationService;

    @Autowired
    private OutboxRepository outboxRepository;

    @Test
    @DisplayName("레이드 생성 → 참여 신청 → 인증 후 Outbox 에 참여 관련 이벤트가 적재된다")
    void participationFlow_createApplyVerify_outboxHasParticipationEvents() {
        // given
        final UUID creatorId = UUID.randomUUID();
        final UUID userId = UUID.randomUUID();
        final OffsetDateTime scheduledAt = OffsetDateTime.now().minusMinutes(35);
        final OffsetDateTime endAt = scheduledAt.plusHours(2);
        final long beforeCount = this.outboxRepository.count();

        // when — 레이드 생성
        final Raid raid = this.raidService.createCitizenRaid(
                creatorId, "참여 플로우 테스트", null, null,
                null, null, 10, scheduledAt, endAt);

        // when — 참여 신청 (SCHEDULED 상태에서만 가능)
        final EngagementParticipation participation =
                this.participationService.apply(raid.getId(), userId, ActorState.REGISTERED);

        // when — 레이드 활성화 (raw QR 토큰 발급)
        final HostQrSessionResponse qrSession = this.raidService.activate(raid.getId(), creatorId);

        // when — raw QR 토큰으로 인증 (외부 path 와 동일한 흐름)
        this.participationService.verifyByRawToken(participation.getId(), userId, qrSession.qrToken());

        // then — Outbox 이벤트 확인
        final long afterCount = this.outboxRepository.count();
        // RaidCreated(1) + ParticipationApplied(1) + RaidActivated(1) + ParticipationVerified(1) = 4
        assertThat(afterCount - beforeCount).isGreaterThanOrEqualTo(4);

        // Participation 이벤트는 aggregateType="Participation" 으로 필터 (aggregateId = participationId)
        final List<OutboxEntity> participationEvents = this.outboxRepository.findAll()
                .stream()
                .filter(e -> TurtleTopics.PARTICIPATION_VERIFIED_V1.equals(e.getTopic()))
                .filter(e -> "Participation".equals(e.getAggregateType()))
                .filter(e -> e.getAggregateId().equals(participation.getId().toString()))
                .toList();

        // ParticipationApplied + ParticipationVerified = 2
        assertThat(participationEvents).hasSizeGreaterThanOrEqualTo(2);
        assertThat(participationEvents).allMatch(e -> e.getPublishedAt() == null);
    }

    @Test
    @DisplayName("completeAllVerified 호출 후 Outbox 에 ParticipationCompleted 이벤트가 적재된다")
    void completeAllVerified_outboxHasCompletedEvent() {
        // given
        final UUID creatorId = UUID.randomUUID();
        final UUID userId = UUID.randomUUID();
        final OffsetDateTime scheduledAt = OffsetDateTime.now().minusMinutes(35);
        final OffsetDateTime endAt = scheduledAt.plusHours(2);

        final Raid raid = this.raidService.createCitizenRaid(
                creatorId, "정산 테스트 레이드", null, null,
                null, null, 5, scheduledAt, endAt);
        final EngagementParticipation participation =
                this.participationService.apply(raid.getId(), userId, ActorState.REGISTERED);
        final HostQrSessionResponse qrSession = this.raidService.activate(raid.getId(), creatorId);
        this.participationService.verifyByRawToken(participation.getId(), userId, qrSession.qrToken());

        final long beforeCount = this.outboxRepository.count();

        // when — 정산
        this.participationService.completeAllVerified(raid.getId());

        // then — ParticipationCompletedEvent 1개 발행
        final long afterCount = this.outboxRepository.count();
        assertThat(afterCount - beforeCount).isEqualTo(1);

        final List<OutboxEntity> completedEvents = this.outboxRepository.findAll()
                .stream()
                .filter(e -> TurtleTopics.PARTICIPATION_VERIFIED_V1.equals(e.getTopic()))
                .filter(e -> "Participation".equals(e.getAggregateType()))
                .filter(e -> e.getAggregateId().equals(participation.getId().toString()))
                .filter(e -> e.getPublishedAt() == null)
                .toList();
        assertThat(completedEvents).isNotEmpty();
    }
}
