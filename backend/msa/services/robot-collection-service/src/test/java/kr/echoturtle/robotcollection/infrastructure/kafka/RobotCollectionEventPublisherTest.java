package kr.echoturtle.robotcollection.infrastructure.kafka;

import kr.echoturtle.common.domain.UuidV7Generator;
import kr.echoturtle.common.event.CloudEventEnvelope;
import kr.echoturtle.common.event.OutboxPublisher;
import kr.echoturtle.common.event.TurtleTopics;
import kr.echoturtle.robotcollection.domain.CollectionEvent;
import kr.echoturtle.robotcollection.domain.CollectionSource;
import kr.echoturtle.robotcollection.domain.TrashType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link RobotCollectionEventPublisher} 단위 테스트.
 *
 * <p>{@link OutboxPublisher} 와 {@link UuidV7Generator} 를 Mock 으로 격리하고,
 * Outbox publish 호출 시 {@link RobotCollectionEventPublisher.CollectionRecordedPayload}
 * 에 raidId / weightG 필드가 올바르게 매핑되는지 검증한다.</p>
 *
 * <p>Happy : Edge : Negative = 40 : 30 : 30 비율을 준수한다.</p>
 *
 * @since 2026-05-13
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("RobotCollectionEventPublisher 단위 테스트")
class RobotCollectionEventPublisherTest {

    @Mock
    private OutboxPublisher outboxPublisher;

    @Mock
    private UuidV7Generator uuidV7Generator;

    @InjectMocks
    private RobotCollectionEventPublisher publisher;

    // ---------------------------------------------------------------------------
    // Happy Path (40%)
    // ---------------------------------------------------------------------------

    @Nested
    @DisplayName("Happy: publishCollectionRecorded 정상 발행")
    class PublishCollectionRecorded {

        @Test
        @DisplayName("raidId 와 weightG 가 있는 이벤트를 발행하면 payload 에 두 필드가 포함된다")
        void raidId_weightG_있는_이벤트_발행() {
            // given
            final UUID collectionId = UUID.randomUUID();
            final UUID raidId = UUID.randomUUID();
            final UUID eventId = UUID.randomUUID();
            final OffsetDateTime now = OffsetDateTime.now();

            final CollectionEvent event = buildEvent(collectionId, raidId, TrashType.PLASTIC, 2, 150, now);
            when(uuidV7Generator.next()).thenReturn(eventId);

            final ArgumentCaptor<CloudEventEnvelope> envelopeCaptor =
                    ArgumentCaptor.forClass(CloudEventEnvelope.class);

            // when
            publisher.publishCollectionRecorded(event);

            // then
            verify(outboxPublisher).publish(
                    eq("CollectionEvent"),
                    eq(collectionId.toString()),
                    eq(TurtleTopics.COLLECTION_RECORDED_V1),
                    envelopeCaptor.capture(),
                    eq(collectionId.toString()),
                    isNull(),
                    isNull()
            );

            final CloudEventEnvelope captured = envelopeCaptor.getValue();
            assertThat(captured).isNotNull();
            final RobotCollectionEventPublisher.CollectionRecordedPayload payload =
                    (RobotCollectionEventPublisher.CollectionRecordedPayload) captured.data();

            assertThat(payload.collectionId()).isEqualTo(collectionId.toString());
            assertThat(payload.raidId()).isEqualTo(raidId);
            assertThat(payload.trashType()).isEqualTo(TrashType.PLASTIC.name());
            assertThat(payload.count()).isEqualTo(2);
            assertThat(payload.weightG()).isEqualTo(150);
            assertThat(payload.collectedAt()).isEqualTo(now);
        }

        @Test
        @DisplayName("CloudEvents source 가 CE_SOURCE 상수와 일치한다")
        void cloudEvents_source_검증() {
            // given
            final UUID collectionId = UUID.randomUUID();
            when(uuidV7Generator.next()).thenReturn(UUID.randomUUID());

            final CollectionEvent event = buildEvent(
                    collectionId, null, TrashType.METAL, 1, null, OffsetDateTime.now());

            final ArgumentCaptor<CloudEventEnvelope> envelopeCaptor =
                    ArgumentCaptor.forClass(CloudEventEnvelope.class);

            // when
            publisher.publishCollectionRecorded(event);

            // then
            verify(outboxPublisher).publish(any(), any(), any(), envelopeCaptor.capture(), any(), any(), any());
            assertThat(envelopeCaptor.getValue().source())
                    .isEqualTo(RobotCollectionEventPublisher.CE_SOURCE);
        }

        @Test
        @DisplayName("Outbox publish 토픽이 COLLECTION_RECORDED_V1 상수와 일치한다")
        void outbox_토픽_검증() {
            // given
            when(uuidV7Generator.next()).thenReturn(UUID.randomUUID());
            final CollectionEvent event = buildEvent(
                    UUID.randomUUID(), null, TrashType.PAPER, 1, null, OffsetDateTime.now());

            // when
            publisher.publishCollectionRecorded(event);

            // then
            verify(outboxPublisher).publish(
                    any(), any(),
                    eq(TurtleTopics.COLLECTION_RECORDED_V1),
                    any(), any(), any(), any()
            );
        }
    }

    // ---------------------------------------------------------------------------
    // Edge Case (30%)
    // ---------------------------------------------------------------------------

    @Nested
    @DisplayName("Edge: nullable 필드 처리")
    class EdgeCases {

        @Test
        @DisplayName("raidId 가 null 인 이벤트를 발행하면 payload.raidId 가 null 이다")
        void raidId_null_이벤트_발행() {
            // given
            when(uuidV7Generator.next()).thenReturn(UUID.randomUUID());
            final CollectionEvent event = buildEvent(
                    UUID.randomUUID(), null, TrashType.GLASS, 1, null, OffsetDateTime.now());

            final ArgumentCaptor<CloudEventEnvelope> envelopeCaptor =
                    ArgumentCaptor.forClass(CloudEventEnvelope.class);

            // when
            publisher.publishCollectionRecorded(event);

            // then
            verify(outboxPublisher).publish(any(), any(), any(), envelopeCaptor.capture(), any(), any(), any());
            final RobotCollectionEventPublisher.CollectionRecordedPayload payload =
                    (RobotCollectionEventPublisher.CollectionRecordedPayload) envelopeCaptor.getValue().data();

            assertThat(payload.raidId()).isNull();
        }

        @Test
        @DisplayName("weightG 가 null 인 이벤트를 발행하면 payload.weightG 가 null 이다")
        void weightG_null_이벤트_발행() {
            // given
            when(uuidV7Generator.next()).thenReturn(UUID.randomUUID());
            final CollectionEvent event = buildEvent(
                    UUID.randomUUID(), UUID.randomUUID(), TrashType.ORGANIC, 3, null, OffsetDateTime.now());

            final ArgumentCaptor<CloudEventEnvelope> envelopeCaptor =
                    ArgumentCaptor.forClass(CloudEventEnvelope.class);

            // when
            publisher.publishCollectionRecorded(event);

            // then
            verify(outboxPublisher).publish(any(), any(), any(), envelopeCaptor.capture(), any(), any(), any());
            final RobotCollectionEventPublisher.CollectionRecordedPayload payload =
                    (RobotCollectionEventPublisher.CollectionRecordedPayload) envelopeCaptor.getValue().data();

            assertThat(payload.weightG()).isNull();
        }

        @Test
        @DisplayName("raidId 와 weightG 모두 null 인 이벤트를 발행해도 정상 처리된다")
        void raidId_weightG_모두_null_이벤트_발행() {
            // given
            final UUID collectionId = UUID.randomUUID();
            when(uuidV7Generator.next()).thenReturn(UUID.randomUUID());
            final CollectionEvent event = buildEvent(
                    collectionId, null, TrashType.OTHER, 1, null, OffsetDateTime.now());

            final ArgumentCaptor<CloudEventEnvelope> envelopeCaptor =
                    ArgumentCaptor.forClass(CloudEventEnvelope.class);

            // when
            publisher.publishCollectionRecorded(event);

            // then
            verify(outboxPublisher).publish(any(), any(), any(), envelopeCaptor.capture(), any(), any(), any());
            final RobotCollectionEventPublisher.CollectionRecordedPayload payload =
                    (RobotCollectionEventPublisher.CollectionRecordedPayload) envelopeCaptor.getValue().data();

            assertThat(payload.collectionId()).isEqualTo(collectionId.toString());
            assertThat(payload.raidId()).isNull();
            assertThat(payload.weightG()).isNull();
        }
    }

    // ---------------------------------------------------------------------------
    // Negative (30%)
    // ---------------------------------------------------------------------------

    @Nested
    @DisplayName("Negative: payload 필드 매핑 오류 방어")
    class NegativeCases {

        @Test
        @DisplayName("다른 raidId 를 가진 이벤트 발행 시 payload.raidId 가 혼용되지 않는다")
        void 다른_raidId_혼용_방지() {
            // given
            when(uuidV7Generator.next()).thenReturn(UUID.randomUUID());
            final UUID raidIdA = UUID.randomUUID();
            final UUID raidIdB = UUID.randomUUID();

            final CollectionEvent eventA = buildEvent(
                    UUID.randomUUID(), raidIdA, TrashType.PLASTIC, 1, null, OffsetDateTime.now());
            final CollectionEvent eventB = buildEvent(
                    UUID.randomUUID(), raidIdB, TrashType.METAL, 1, null, OffsetDateTime.now());

            final ArgumentCaptor<CloudEventEnvelope> captor =
                    ArgumentCaptor.forClass(CloudEventEnvelope.class);

            // when
            publisher.publishCollectionRecorded(eventA);
            publisher.publishCollectionRecorded(eventB);

            // then
            verify(outboxPublisher, org.mockito.Mockito.times(2))
                    .publish(any(), any(), any(), captor.capture(), any(), any(), any());

            final var payloads = captor.getAllValues().stream()
                    .map(e -> (RobotCollectionEventPublisher.CollectionRecordedPayload) e.data())
                    .toList();

            assertThat(payloads.get(0).raidId()).isEqualTo(raidIdA);
            assertThat(payloads.get(1).raidId()).isEqualTo(raidIdB);
            assertThat(payloads.get(0).raidId()).isNotEqualTo(payloads.get(1).raidId());
        }

        @Test
        @DisplayName("서로 다른 weightG 를 가진 이벤트 발행 시 payload.weightG 가 혼용되지 않는다")
        void 다른_weightG_혼용_방지() {
            // given
            when(uuidV7Generator.next()).thenReturn(UUID.randomUUID());
            final CollectionEvent eventLight = buildEvent(
                    UUID.randomUUID(), null, TrashType.PAPER, 1, 100, OffsetDateTime.now());
            final CollectionEvent eventHeavy = buildEvent(
                    UUID.randomUUID(), null, TrashType.GLASS, 1, 500, OffsetDateTime.now());

            final ArgumentCaptor<CloudEventEnvelope> captor =
                    ArgumentCaptor.forClass(CloudEventEnvelope.class);

            // when
            publisher.publishCollectionRecorded(eventLight);
            publisher.publishCollectionRecorded(eventHeavy);

            // then
            verify(outboxPublisher, org.mockito.Mockito.times(2))
                    .publish(any(), any(), any(), captor.capture(), any(), any(), any());

            final var payloads = captor.getAllValues().stream()
                    .map(e -> (RobotCollectionEventPublisher.CollectionRecordedPayload) e.data())
                    .toList();

            assertThat(payloads.get(0).weightG()).isEqualTo(100);
            assertThat(payloads.get(1).weightG()).isEqualTo(500);
        }

        @Test
        @DisplayName("CollectionRecordedPayload.from 은 source 가 ROBOT_AUTO 이름으로 직렬화된다")
        void source_직렬화_검증() {
            // given
            final CollectionEvent event = buildEvent(
                    UUID.randomUUID(), null, TrashType.PLASTIC, 1, null, OffsetDateTime.now());

            // when
            final RobotCollectionEventPublisher.CollectionRecordedPayload payload =
                    RobotCollectionEventPublisher.CollectionRecordedPayload.from(event);

            // then
            assertThat(payload.source()).isEqualTo(CollectionSource.ROBOT_AUTO.name());
        }
    }

    // ---------------------------------------------------------------------------
    // Helper
    // ---------------------------------------------------------------------------

    /**
     * 테스트용 {@link CollectionEvent} 를 생성한다.
     *
     * @param id          수거 이벤트 UUID
     * @param raidId      연관 레이드 UUID. null 허용
     * @param trashType   쓰레기 유형
     * @param count       수거 개수
     * @param weightG     수거 무게(그램). null 허용
     * @param collectedAt 수거 발생 시각
     * @return 수거 이벤트 인스턴스
     */
    private CollectionEvent buildEvent(
            final UUID id,
            final UUID raidId,
            final TrashType trashType,
            final int count,
            final Integer weightG,
            final OffsetDateTime collectedAt) {
        return CollectionEvent.builder()
                .id(id)
                .robotId(UUID.randomUUID())
                .raidId(raidId)
                .source(CollectionSource.ROBOT_AUTO)
                .trashType(trashType)
                .count(count)
                .weightG(weightG)
                .collectedAt(collectedAt)
                .build();
    }
}
