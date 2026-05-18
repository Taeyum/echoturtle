package kr.echoturtle.engagement.infrastructure.kafka;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import kr.echoturtle.common.event.TurtleEventTypes;
import kr.echoturtle.engagement.application.sse.EmitterRegistry;
import kr.echoturtle.engagement.application.sse.SseConnection;
import kr.echoturtle.engagement.application.sse.SseMetrics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link TrashDetectionSseConsumer#process(String, String, String)} 단위 테스트.
 *
 * <p>header 검증·skip 분기, payload 파싱, broadcast fan-out, IOException 처리,
 * 중복 소비 deregister 등 핵심 분기를 직접 호출로 커버한다.</p>
 *
 * @since 2026-05
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("TrashDetectionSseConsumer process() 단위 테스트")
class TrashDetectionSseConsumerTest {

    private static final String VALID_SOURCE = "/turtle/robot-collection-service";
    private static final String VALID_TYPE = TurtleEventTypes.TRASH_DETECTION_RECORDED_V1;

    @Mock
    private EmitterRegistry emitterRegistry;

    @Mock
    private SseMetrics sseMetrics;

    @Mock
    private SseConnection sseConnection;

    @Mock
    private SseEmitter sseEmitter;

    private TrashDetectionSseConsumer consumer;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        this.objectMapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        this.consumer = new TrashDetectionSseConsumer(this.objectMapper, this.emitterRegistry, this.sseMetrics);
    }

    // ─── Happy Path ──────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: 정상 이벤트 fan-out")
    class HappyBroadcast {

        @Test
        @DisplayName("유효한 ce_source/ce_type 과 정상 payload 로 process() 호출 시 SSE 이벤트를 broadcast 한다")
        void process_validEvent_broadcasts() throws IOException {
            // Given
            final UUID raidId = UUID.randomUUID();
            final UUID detectionId = UUID.randomUUID();
            final UUID connId = UUID.randomUUID();
            when(emitterRegistry.getByRaidId(raidId))
                    .thenReturn(Map.of(connId, sseConnection));

            final String payload = buildEnvelope(raidId, detectionId, "PLASTIC", 0.95);

            // When
            consumer.process(payload, VALID_SOURCE, VALID_TYPE);

            // Then
            verify(sseConnection, times(1)).send(any());
            verify(sseMetrics, times(1)).incrementEventsSent();
        }

        @Test
        @DisplayName("구독자가 없는 raidId 이면 broadcast 를 시도하지 않는다")
        void process_noSubscribers_skips() throws IOException {
            // Given
            final UUID raidId = UUID.randomUUID();
            when(emitterRegistry.getByRaidId(raidId)).thenReturn(Map.of());

            final String payload = buildEnvelope(raidId, UUID.randomUUID(), "PLASTIC", 0.95);

            // When
            consumer.process(payload, VALID_SOURCE, VALID_TYPE);

            // Then
            verify(sseConnection, never()).send(any());
            verify(sseMetrics, never()).incrementEventsSent();
        }
    }

    // ─── Edge Case ───────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 연결 오류 deregister")
    class EdgeCases {

        @Test
        @DisplayName("send() 에서 IOException 발생 시 해당 connectionId 를 deregister 하고 emitter.complete() 를 호출한다")
        void process_sendThrowsIoException_deregisters() throws IOException {
            // Given
            final UUID raidId = UUID.randomUUID();
            final UUID connId = UUID.randomUUID();
            when(sseConnection.getConnectionId()).thenReturn(connId);
            when(sseConnection.getEmitter()).thenReturn(sseEmitter);
            when(emitterRegistry.getByRaidId(raidId))
                    .thenReturn(new ConcurrentHashMap<>(Map.of(connId, sseConnection)));
            org.mockito.Mockito.doThrow(new IOException("broken pipe"))
                    .when(sseConnection).send(any());

            final String payload = buildEnvelope(raidId, UUID.randomUUID(), "PLASTIC", 0.91);

            // When
            consumer.process(payload, VALID_SOURCE, VALID_TYPE);

            // Then
            verify(emitterRegistry, times(1)).deregister(raidId, connId);
            verify(sseEmitter, times(1)).complete();
            verify(sseMetrics, never()).incrementEventsSent();
        }

        @Test
        @DisplayName("raidId 가 null 인 payload 이면 broadcast 를 시도하지 않는다")
        void process_nullRaidId_skips() {
            // Given
            final String payloadNoRaidId = buildEnvelopeNullRaidId();

            // When
            consumer.process(payloadNoRaidId, VALID_SOURCE, VALID_TYPE);

            // Then
            verify(emitterRegistry, never()).getByRaidId(any());
        }

        @Test
        @DisplayName("data 필드가 없는 envelope 은 파싱 없이 skip 한다")
        void process_missingDataField_skips() {
            // Given
            final String noData = """
                    {"id":"evt-001","source":"/turtle/robot-collection-service"}
                    """;

            // When
            consumer.process(noData, VALID_SOURCE, VALID_TYPE);

            // Then
            verify(emitterRegistry, never()).getByRaidId(any());
        }
    }

    // ─── Negative Test ───────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: header 검증 실패 skip")
    class NegativeHeaderValidation {

        @Test
        @DisplayName("ce_source 가 기대값과 다르면 broadcast 없이 skip 한다")
        void process_wrongCeSource_skips() {
            final String payload = buildEnvelope(UUID.randomUUID(), UUID.randomUUID(), "PLASTIC", 0.9);
            consumer.process(payload, "/wrong/source", VALID_TYPE);
            verify(emitterRegistry, never()).getByRaidId(any());
        }

        @Test
        @DisplayName("ce_type 이 기대값과 다르면 broadcast 없이 skip 한다")
        void process_wrongCeType_skips() {
            final String payload = buildEnvelope(UUID.randomUUID(), UUID.randomUUID(), "PLASTIC", 0.9);
            consumer.process(payload, VALID_SOURCE, "turtle.other.event.v1");
            verify(emitterRegistry, never()).getByRaidId(any());
        }

        @Test
        @DisplayName("ce_source 가 null 이면 broadcast 없이 skip 한다")
        void process_nullCeSource_skips() {
            final String payload = buildEnvelope(UUID.randomUUID(), UUID.randomUUID(), "PLASTIC", 0.9);
            consumer.process(payload, null, VALID_TYPE);
            verify(emitterRegistry, never()).getByRaidId(any());
        }

        @Test
        @DisplayName("payload JSON 이 깨진 경우 broadcast 없이 skip 한다")
        void process_malformedJson_skips() {
            consumer.process("{not json}", VALID_SOURCE, VALID_TYPE);
            verify(emitterRegistry, never()).getByRaidId(any());
        }
    }

    // ─── helpers ─────────────────────────────────────────────────────────────────

    private static String buildEnvelope(final UUID raidId, final UUID detectionId,
                                        final String className, final double confidence) {
        return String.format("""
                {
                  "id": "%s",
                  "source": "/turtle/robot-collection-service",
                  "type": "%s",
                  "data": {
                    "raidId": "%s",
                    "detectionId": "%s",
                    "classId": 1,
                    "className": "%s",
                    "confidence": %s,
                    "detectionStatus": "DETECTED",
                    "observedAt": "2026-05-18T10:00:00+09:00",
                    "receivedAt": "2026-05-18T10:00:01+09:00",
                    "imageUrl": null
                  }
                }
                """,
                UUID.randomUUID(), TurtleEventTypes.TRASH_DETECTION_RECORDED_V1,
                raidId, detectionId, className, confidence);
    }

    private static String buildEnvelopeNullRaidId() {
        return String.format("""
                {
                  "id": "%s",
                  "source": "/turtle/robot-collection-service",
                  "type": "%s",
                  "data": {
                    "raidId": null,
                    "detectionId": "%s",
                    "classId": 1,
                    "className": "PLASTIC",
                    "confidence": 0.88,
                    "detectionStatus": "DETECTED",
                    "observedAt": "2026-05-18T10:00:00+09:00",
                    "receivedAt": "2026-05-18T10:00:01+09:00",
                    "imageUrl": null
                  }
                }
                """,
                UUID.randomUUID(), TurtleEventTypes.TRASH_DETECTION_RECORDED_V1,
                UUID.randomUUID());
    }
}
