package kr.echoturtle.robotcollection.infrastructure.kafka;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import kr.echoturtle.common.event.TurtleEventTypes;
import kr.echoturtle.robotcollection.application.TrashDetectionRecorderService;
import kr.echoturtle.robotcollection.application.event.TrashDetectionDetectedEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * {@link TrashDetectionConsumer} 단위 테스트.
 *
 * <p>핵심 회귀 시나리오:
 * <ul>
 *   <li>의도된 skip (ce_source 부재 / mismatch / unknown ce_type) 은 silent return</li>
 *   <li>JSON parse 실패 / 역직렬화 실패는 {@link IllegalStateException} rethrow
 *       (Kafka {@code DefaultErrorHandler} 의 retry/DLT 정책 정합)</li>
 *   <li>정상 이벤트는 {@link TrashDetectionRecorderService#record} 에 위임</li>
 * </ul>
 *
 * <p>Happy : Edge : Negative = 40 : 30 : 30.</p>
 *
 * @since 2026-05-17
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("TrashDetectionConsumer 단위 테스트")
class TrashDetectionConsumerTest {

    private static final String EXPECTED_SOURCE = "/turtle/mqtt-bridge-service";
    private static final String EXPECTED_TYPE = TurtleEventTypes.TRASH_DETECTED_V1;
    private static final OffsetDateTime NOW = OffsetDateTime.of(2026, 5, 17, 12, 0, 0, 0, ZoneOffset.UTC);

    @Mock
    private TrashDetectionRecorderService recorderService;

    @Spy
    private ObjectMapper objectMapper = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    @InjectMocks
    private TrashDetectionConsumer consumer;

    private String validEnvelope() throws Exception {
        final TrashDetectionDetectedEvent event = new TrashDetectionDetectedEvent(
                "trash-001",
                "device-A",
                1,
                "PLASTIC",
                "DETECTED",
                NOW,
                null,
                new TrashDetectionDetectedEvent.Position(1.0, 2.0, 0.0),
                null,
                new TrashDetectionDetectedEvent.Size(0.3, 0.3, 0.1),
                0.95,
                "https://example.com/image.jpg"
        );
        final Map<String, Object> envelope = Map.of(
                "specversion", "1.0",
                "id", UUID.randomUUID().toString(),
                "source", EXPECTED_SOURCE,
                "type", EXPECTED_TYPE,
                "data", event
        );
        return this.objectMapper.writeValueAsString(envelope);
    }

    // ─── Happy: 정상 이벤트 위임 ──────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: 정상 감지 이벤트 recorderService 위임")
    class HappyDispatch {

        @Test
        @DisplayName("올바른 ce_source + ce_type 이면 recorderService.record 를 호출한다")
        void 정상_이벤트_위임() throws Exception {
            // given
            final String envelope = validEnvelope();

            // when
            consumer.onTrashDetected(envelope, EXPECTED_SOURCE, EXPECTED_TYPE, "TURTLE-001");

            // then
            verify(recorderService).record(any(TrashDetectionDetectedEvent.class), any(String.class));
        }

        @Test
        @DisplayName("raidId=null 인 이벤트도 recorderService.record 를 호출한다")
        void raidId_null_이벤트_위임() throws Exception {
            // given — raidId null 은 valid (mqtt-bridge 가 null 로 발행)
            final String envelope = validEnvelope();

            // when
            consumer.onTrashDetected(envelope, EXPECTED_SOURCE, EXPECTED_TYPE, "TURTLE-001");

            // then
            verify(recorderService).record(any(TrashDetectionDetectedEvent.class), any(String.class));
        }
    }

    // ─── Edge: 의도된 skip (silent return) ──────────────────────────────────────

    @Nested
    @DisplayName("Edge: 의도된 skip — silent return")
    class IntentionalSkip {

        @Test
        @DisplayName("ce_source 헤더 부재 시 skip — recorderService 미호출")
        void ceSource_부재_skip() {
            // when
            consumer.onTrashDetected("{}", null, EXPECTED_TYPE, "TURTLE-001");

            // then
            verify(recorderService, never()).record(any(), any());
        }

        @Test
        @DisplayName("ce_type 헤더 부재 시 skip — recorderService 미호출")
        void ceType_부재_skip() {
            // when
            consumer.onTrashDetected("{}", EXPECTED_SOURCE, null, "TURTLE-001");

            // then
            verify(recorderService, never()).record(any(), any());
        }

        @Test
        @DisplayName("foreign ce_source 일 때 skip — recorderService 미호출")
        void foreign_ceSource_skip() {
            // when
            consumer.onTrashDetected("{}", "/turtle/other-service", EXPECTED_TYPE, "TURTLE-001");

            // then
            verify(recorderService, never()).record(any(), any());
        }

        @Test
        @DisplayName("알 수 없는 ce_type 일 때 skip — recorderService 미호출")
        void unknown_ceType_skip() throws Exception {
            // given — envelope 자체는 정상 JSON
            final Map<String, Object> envelope = Map.of(
                    "specversion", "1.0",
                    "id", UUID.randomUUID().toString(),
                    "source", EXPECTED_SOURCE,
                    "type", "turtle.trash.unknown.v1",
                    "data", Map.of()
            );
            final String json = objectMapper.writeValueAsString(envelope);

            // when
            consumer.onTrashDetected(json, EXPECTED_SOURCE, "turtle.trash.unknown.v1", "TURTLE-001");

            // then
            verify(recorderService, never()).record(any(), any());
        }
    }

    // ─── Negative: rethrow → DLT 정책 적용 ─────────────────────────────────────

    @Nested
    @DisplayName("Negative: rethrow 로 Kafka DLT 정책 적용")
    class RethrowForDlt {

        @Test
        @DisplayName("envelope JSON parse 실패 시 IllegalStateException rethrow")
        void 유효하지_않은_JSON_rethrow() {
            // given
            final String malformedJson = "{not valid json";

            // when & then
            assertThatThrownBy(() ->
                    consumer.onTrashDetected(malformedJson, EXPECTED_SOURCE, EXPECTED_TYPE, "TURTLE-001"))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("envelope parse 실패");
            verify(recorderService, never()).record(any(), any());
        }

        @Test
        @DisplayName("data 역직렬화 실패 시 IllegalStateException rethrow")
        void data_역직렬화_실패_rethrow() throws Exception {
            // given — data 가 문자열인데 TrashDetectionDetectedEvent 로 역직렬화 시도
            final Map<String, Object> envelope = Map.of(
                    "specversion", "1.0",
                    "id", UUID.randomUUID().toString(),
                    "source", EXPECTED_SOURCE,
                    "type", EXPECTED_TYPE,
                    "data", "not-an-object"
            );
            final String json = objectMapper.writeValueAsString(envelope);

            // when & then
            assertThatThrownBy(() ->
                    consumer.onTrashDetected(json, EXPECTED_SOURCE, EXPECTED_TYPE, "TURTLE-001"))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("data deserialize 실패");
            verify(recorderService, never()).record(any(), any());
        }

        @Test
        @DisplayName("recorderService 가 RuntimeException 던지면 그대로 rethrow")
        void recorderService_예외_rethrow() throws Exception {
            // given
            final String envelope = validEnvelope();
            org.mockito.BDDMockito.willThrow(new org.springframework.dao.DataAccessResourceFailureException("db down"))
                    .given(recorderService).record(any(), any());

            // when & then
            assertThatThrownBy(() ->
                    consumer.onTrashDetected(envelope, EXPECTED_SOURCE, EXPECTED_TYPE, "TURTLE-001"))
                    .isInstanceOf(org.springframework.dao.DataAccessException.class)
                    .hasMessageContaining("db down");
        }
    }
}
