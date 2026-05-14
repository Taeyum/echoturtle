package kr.echoturtle.notification.infrastructure.kafka;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import kr.echoturtle.notification.application.port.NotificationProducerPort;
import kr.echoturtle.notification.domain.NotificationType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * {@link NotificationEventConsumer} 의 ce_type 분기 + envelope parsing + fan-out 회귀 방지 단위 테스트.
 *
 * <p>실제 운영 payload 는 engagement-service 의 OutboxPublisher 가 CloudEventEnvelope 전체를
 * 직렬화해 Kafka value 로 보내므로, 본 테스트는 envelope wrapper 안에 도메인 event data 를
 * 넣는 형식의 JSON 으로 검증한다. 단순 top-level recipientId 형태로 검증하면 실 contract 와
 * 어긋난 dead code 만 잠그게 되어 회귀를 못 막는다.</p>
 *
 * <p>주요 검증 축:
 * <ul>
 *   <li>turtle.* prefix 의 raid completed / cancelled 가 participantUserIds 만큼 fan-out 한다.</li>
 *   <li>engagement.* prefix (legacy) 는 무시한다 — ce_type prefix mismatch 결함 재발 방지.</li>
 *   <li>참여자 목록이 비어 있으면 produce 호출 0회 (skip).</li>
 *   <li>data 필드 누락 / ce_source 가드 / ce_type 가드 기존 동작 유지.</li>
 * </ul></p>
 *
 * @since 2026-05-15
 */
@DisplayName("NotificationEventConsumer envelope parsing + fan-out")
class NotificationEventConsumerTest {

    private static final String VALID_RAID_SOURCE = "/turtle/engagement-service";

    private NotificationProducerPort producerPort;
    private NotificationEventConsumer consumer;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        this.producerPort = mock(NotificationProducerPort.class);
        // Spring Boot 의 default ObjectMapper 가 FAIL_ON_UNKNOWN_PROPERTIES=false 인 동작을
        // mirror 한다. engagement 가 향후 source JSON 에 새 필드를 추가해도 consumer 가
        // 안전하게 무시하는 동작 — 운영과 정합.
        this.objectMapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
        final MeterRegistry meterRegistry = new SimpleMeterRegistry();
        this.consumer = new NotificationEventConsumer(this.producerPort, this.objectMapper, meterRegistry);
    }

    @Nested
    @DisplayName("turtle.* prefix + envelope wrapped — fan-out 동작")
    class TurtlePrefixFanOut {

        @Test
        @DisplayName("turtle.raid.completed.v1 수신 시 participantUserIds 인원 수만큼 RAID_COMPLETED 알림이 fan-out 된다")
        void completed_fans_out_to_each_participant() throws Exception {
            final UUID raidId = UUID.randomUUID();
            final UUID participantA = UUID.randomUUID();
            final UUID participantB = UUID.randomUUID();
            final UUID participantC = UUID.randomUUID();
            final String envelope = buildEnvelope(
                    "turtle.raid.completed.v1",
                    completedData(raidId, "OFFICIAL",
                            OffsetDateTime.of(2026, 5, 15, 0, 0, 0, 0, ZoneOffset.UTC),
                            List.of(participantA, participantB, participantC)));

            consumer.consumeRaidLifecycle(envelope, VALID_RAID_SOURCE, "turtle.raid.completed.v1");

            verify(producerPort, times(1)).produce(
                    eq(participantA), eq(NotificationType.RAID_COMPLETED),
                    eq("레이드가 완료되었습니다!"), eq("참여하신 레이드가 완료되었습니다."),
                    eq("/raids/" + raidId));
            verify(producerPort, times(1)).produce(
                    eq(participantB), eq(NotificationType.RAID_COMPLETED),
                    eq("레이드가 완료되었습니다!"), eq("참여하신 레이드가 완료되었습니다."),
                    eq("/raids/" + raidId));
            verify(producerPort, times(1)).produce(
                    eq(participantC), eq(NotificationType.RAID_COMPLETED),
                    eq("레이드가 완료되었습니다!"), eq("참여하신 레이드가 완료되었습니다."),
                    eq("/raids/" + raidId));
        }

        @Test
        @DisplayName("turtle.raid.cancelled.v1 수신 시 participantUserIds 인원 수만큼 RAID_CANCELLED 알림이 fan-out 된다")
        void cancelled_fans_out_to_each_participant() throws Exception {
            final UUID raidId = UUID.randomUUID();
            final UUID participantA = UUID.randomUUID();
            final UUID participantB = UUID.randomUUID();
            final String envelope = buildEnvelope(
                    "turtle.raid.cancelled.v1",
                    cancelledData(raidId,
                            OffsetDateTime.of(2026, 5, 15, 0, 0, 0, 0, ZoneOffset.UTC),
                            List.of(participantA, participantB)));

            consumer.consumeRaidLifecycle(envelope, VALID_RAID_SOURCE, "turtle.raid.cancelled.v1");

            verify(producerPort, times(1)).produce(
                    eq(participantA), eq(NotificationType.RAID_CANCELLED),
                    eq("레이드가 취소되었습니다."), eq("참여하신 레이드가 취소되었습니다."),
                    eq("/raids/" + raidId));
            verify(producerPort, times(1)).produce(
                    eq(participantB), eq(NotificationType.RAID_CANCELLED),
                    eq("레이드가 취소되었습니다."), eq("참여하신 레이드가 취소되었습니다."),
                    eq("/raids/" + raidId));
        }

        @Test
        @DisplayName("participantUserIds 가 빈 목록이면 produce 가 호출되지 않는다 (skip)")
        void empty_participant_list_skips_produce() throws Exception {
            final UUID raidId = UUID.randomUUID();
            final String envelope = buildEnvelope(
                    "turtle.raid.cancelled.v1",
                    cancelledData(raidId,
                            OffsetDateTime.of(2026, 5, 15, 0, 0, 0, 0, ZoneOffset.UTC),
                            List.of()));

            consumer.consumeRaidLifecycle(envelope, VALID_RAID_SOURCE, "turtle.raid.cancelled.v1");

            verify(producerPort, never()).produce(any(), any(), any(), any(), any());
        }
    }

    @Nested
    @DisplayName("engagement.* legacy prefix — 회귀 방지")
    class LegacyPrefixIgnored {

        @Test
        @DisplayName("envelope-wrapped engagement.raid.completed.v1 수신 시 produce 가 호출되지 않는다")
        void legacy_completed_does_not_produce() throws Exception {
            final UUID raidId = UUID.randomUUID();
            final String envelope = buildEnvelope(
                    "engagement.raid.completed.v1",
                    completedData(raidId, "OFFICIAL",
                            OffsetDateTime.of(2026, 5, 15, 0, 0, 0, 0, ZoneOffset.UTC),
                            List.of(UUID.randomUUID())));

            consumer.consumeRaidLifecycle(envelope, VALID_RAID_SOURCE, "engagement.raid.completed.v1");

            verify(producerPort, never()).produce(any(), any(), any(), any(), any());
        }

        @Test
        @DisplayName("envelope-wrapped engagement.raid.cancelled.v1 수신 시 produce 가 호출되지 않는다")
        void legacy_cancelled_does_not_produce() throws Exception {
            final UUID raidId = UUID.randomUUID();
            final String envelope = buildEnvelope(
                    "engagement.raid.cancelled.v1",
                    cancelledData(raidId,
                            OffsetDateTime.of(2026, 5, 15, 0, 0, 0, 0, ZoneOffset.UTC),
                            List.of(UUID.randomUUID())));

            consumer.consumeRaidLifecycle(envelope, VALID_RAID_SOURCE, "engagement.raid.cancelled.v1");

            verify(producerPort, never()).produce(any(), any(), any(), any(), any());
        }
    }

    @Nested
    @DisplayName("envelope / header 가드")
    class EnvelopeAndHeaderGuards {

        @Test
        @DisplayName("envelope 의 data 필드가 누락되면 produce 가 호출되지 않는다")
        void missing_data_field_does_not_produce() throws Exception {
            final String envelopeWithoutData =
                    "{\"id\":\"" + UUID.randomUUID() + "\","
                            + "\"source\":\"" + VALID_RAID_SOURCE + "\","
                            + "\"type\":\"turtle.raid.cancelled.v1\","
                            + "\"specversion\":\"1.0\"}";

            consumer.consumeRaidLifecycle(envelopeWithoutData, VALID_RAID_SOURCE, "turtle.raid.cancelled.v1");

            verify(producerPort, never()).produce(any(), any(), any(), any(), any());
        }

        @Test
        @DisplayName("ce_source 가 null 이면 알림을 생성하지 않는다")
        void null_source_does_not_produce() throws Exception {
            final UUID raidId = UUID.randomUUID();
            final String envelope = buildEnvelope(
                    "turtle.raid.cancelled.v1",
                    cancelledData(raidId, OffsetDateTime.now(ZoneOffset.UTC), List.of(UUID.randomUUID())));

            consumer.consumeRaidLifecycle(envelope, null, "turtle.raid.cancelled.v1");

            verify(producerPort, never()).produce(any(), any(), any(), any(), any());
        }

        @Test
        @DisplayName("ce_source 가 EXPECTED 와 불일치하면 알림을 생성하지 않는다")
        void mismatched_source_does_not_produce() throws Exception {
            final UUID raidId = UUID.randomUUID();
            final String envelope = buildEnvelope(
                    "turtle.raid.cancelled.v1",
                    cancelledData(raidId, OffsetDateTime.now(ZoneOffset.UTC), List.of(UUID.randomUUID())));

            consumer.consumeRaidLifecycle(envelope, "/turtle/forged-service", "turtle.raid.cancelled.v1");

            verify(producerPort, never()).produce(any(), any(), any(), any(), any());
        }

        @Test
        @DisplayName("ce_type 가 null 이면 알림을 생성하지 않는다")
        void null_cetype_does_not_produce() throws Exception {
            final UUID raidId = UUID.randomUUID();
            final String envelope = buildEnvelope(
                    "turtle.raid.cancelled.v1",
                    cancelledData(raidId, OffsetDateTime.now(ZoneOffset.UTC), List.of(UUID.randomUUID())));

            consumer.consumeRaidLifecycle(envelope, VALID_RAID_SOURCE, null);

            verify(producerPort, never()).produce(any(), any(), any(), any(), any());
        }
    }

    // ── envelope / data 빌더 헬퍼 ────────────────────────────────────────────────

    /**
     * 본 helper 가 envelope JSON 의 {@code type} 필드에 채우는 ceType 은 실제 분기에 사용되지 않는다.
     * consumer 는 Kafka 헤더의 {@code @Header("ce_type") String ceType} 만 분기 입력으로 사용하며,
     * envelope.type 필드는 인간 가독성 외 역할이 없다. 본 테스트는 호출부의 세 번째 파라미터
     * (헤더 시뮬레이션) 가 실제 분기를 제어함을 전제로 한다.
     */
    private String buildEnvelope(final String ceType, final String dataJson) throws Exception {
        return "{"
                + "\"id\":\"" + UUID.randomUUID() + "\","
                + "\"source\":\"" + VALID_RAID_SOURCE + "\","
                + "\"specversion\":\"1.0\","
                + "\"type\":\"" + ceType + "\","
                + "\"datacontenttype\":\"application/json\","
                + "\"time\":\"2026-05-15T00:00:00Z\","
                + "\"data\":" + dataJson
                + "}";
    }

    private String completedData(final UUID raidId, final String raidType,
                                  final OffsetDateTime completedAt, final List<UUID> participants)
            throws Exception {
        // 본 helper 는 실제 운영 payload schema 를 흉내내기 위해 raidType 과 completedAt 을
        // 포함시키지만, consumer 의 RaidCompletedPayload 는 raidId + participantUserIds 만
        // 매핑한다. 나머지 필드는 FAIL_ON_UNKNOWN_PROPERTIES=false 에 의해 무시되며, source
        // schema 확장이 consumer 동작에 영향을 주지 않는지 검증하는 역할도 한다.
        final String participantsJson = this.objectMapper.writeValueAsString(participants);
        return "{"
                + "\"raidId\":\"" + raidId + "\","
                + "\"raidType\":\"" + raidType + "\","
                + "\"completedAt\":\"" + completedAt + "\","
                + "\"participantUserIds\":" + participantsJson
                + "}";
    }

    private String cancelledData(final UUID raidId,
                                  final OffsetDateTime cancelledAt, final List<UUID> participants)
            throws Exception {
        // {@link #completedData} 와 동일 — cancelledAt 은 운영 schema 모사 목적으로만 포함하며
        // consumer 의 RaidCancelledPayload 에는 매핑되지 않는다.
        final String participantsJson = this.objectMapper.writeValueAsString(participants);
        return "{"
                + "\"raidId\":\"" + raidId + "\","
                + "\"cancelledAt\":\"" + cancelledAt + "\","
                + "\"participantUserIds\":" + participantsJson
                + "}";
    }
}
