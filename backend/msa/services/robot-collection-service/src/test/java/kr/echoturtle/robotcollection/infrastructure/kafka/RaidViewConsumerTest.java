package kr.echoturtle.robotcollection.infrastructure.kafka;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import kr.echoturtle.robotcollection.application.RaidViewProjectionService;
import kr.echoturtle.robotcollection.application.event.RaidActivatedEvent;
import kr.echoturtle.robotcollection.application.event.RaidCancelledEvent;
import kr.echoturtle.robotcollection.application.event.RaidCompletedEvent;
import kr.echoturtle.robotcollection.application.event.RaidCreatedEvent;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * {@link RaidViewConsumer} 단위 테스트.
 *
 * <p>핵심 회귀 시나리오:
 * <ul>
 *   <li>의도된 skip (ce_source 부재 / mismatch / unknown ce_type) 은 silent return</li>
 *   <li>JSON parse 실패 / 역직렬화 실패는 {@link IllegalStateException} rethrow
 *       (Kafka {@code DefaultErrorHandler} 의 retry/DLT 정책 정합)</li>
 *   <li>정상 4 ce_type 은 projection service 위임</li>
 * </ul>
 *
 * @since 2026-05-17
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("RaidViewConsumer 단위 테스트")
class RaidViewConsumerTest {

    private static final String EXPECTED_SOURCE = "/turtle/engagement-service";
    private static final UUID RAID_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final OffsetDateTime NOW = OffsetDateTime.of(2026, 5, 17, 12, 0, 0, 0, ZoneOffset.UTC);

    @Mock
    private RaidViewProjectionService projectionService;

    @Spy
    private ObjectMapper objectMapper = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    @InjectMocks
    private RaidViewConsumer consumer;

    private String envelopeOf(final String ceType, final Object payload) throws Exception {
        final Map<String, Object> envelope = Map.of(
                "specversion", "1.0",
                "id", UUID.randomUUID().toString(),
                "source", EXPECTED_SOURCE,
                "type", ceType,
                "data", payload
        );
        return this.objectMapper.writeValueAsString(envelope);
    }

    // ─── Happy: 정상 projection 위임 ─────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: 정상 4 ce_type projection 위임")
    class HappyDispatch {

        @Test
        @DisplayName("turtle.raid.created.v1 — applyCreated 위임")
        void created_dispatched() throws Exception {
            // given
            final RaidCreatedEvent payload = new RaidCreatedEvent(
                    RAID_ID, "OFFICIAL", UUID.randomUUID(), NOW, NOW.plusHours(1), NOW);
            final String envelope = envelopeOf("turtle.raid.created.v1", payload);

            // when
            consumer.onRaidLifecycle(envelope, EXPECTED_SOURCE, "turtle.raid.created.v1");

            // then
            verify(projectionService).applyCreated(any(RaidCreatedEvent.class));
        }

        @Test
        @DisplayName("turtle.raid.activated.v1 — applyActivated 위임")
        void activated_dispatched() throws Exception {
            // given
            final RaidActivatedEvent payload = new RaidActivatedEvent(RAID_ID, "OFFICIAL", NOW);
            final String envelope = envelopeOf("turtle.raid.activated.v1", payload);

            // when
            consumer.onRaidLifecycle(envelope, EXPECTED_SOURCE, "turtle.raid.activated.v1");

            // then
            verify(projectionService).applyActivated(any(RaidActivatedEvent.class));
        }

        @Test
        @DisplayName("turtle.raid.completed.v1 — applyCompleted 위임")
        void completed_dispatched() throws Exception {
            // given
            final RaidCompletedEvent payload = new RaidCompletedEvent(RAID_ID, "OFFICIAL", NOW);
            final String envelope = envelopeOf("turtle.raid.completed.v1", payload);

            // when
            consumer.onRaidLifecycle(envelope, EXPECTED_SOURCE, "turtle.raid.completed.v1");

            // then
            verify(projectionService).applyCompleted(any(RaidCompletedEvent.class));
        }

        @Test
        @DisplayName("turtle.raid.cancelled.v1 — applyCancelled 위임")
        void cancelled_dispatched() throws Exception {
            // given
            final RaidCancelledEvent payload = new RaidCancelledEvent(RAID_ID, "OFFICIAL", NOW);
            final String envelope = envelopeOf("turtle.raid.cancelled.v1", payload);

            // when
            consumer.onRaidLifecycle(envelope, EXPECTED_SOURCE, "turtle.raid.cancelled.v1");

            // then
            verify(projectionService).applyCancelled(any(RaidCancelledEvent.class));
        }
    }

    // ─── Edge: 의도된 skip (silent return) ─────────────────────────────────────

    @Nested
    @DisplayName("Edge: 의도된 skip — silent return")
    class IntentionalSkip {

        @Test
        @DisplayName("ce_source 헤더 부재 시 skip")
        void ceSource_missing_skip() {
            // when
            consumer.onRaidLifecycle("{}", null, "turtle.raid.created.v1");

            // then
            verify(projectionService, never()).applyCreated(any());
        }

        @Test
        @DisplayName("ce_type 헤더 부재 시 skip")
        void ceType_missing_skip() {
            // when
            consumer.onRaidLifecycle("{}", EXPECTED_SOURCE, null);

            // then
            verify(projectionService, never()).applyCreated(any());
        }

        @Test
        @DisplayName("foreign ce_source 일 때 skip")
        void foreignCeSource_skip() {
            // when
            consumer.onRaidLifecycle("{}", "/turtle/other-service", "turtle.raid.created.v1");

            // then
            verify(projectionService, never()).applyCreated(any());
        }

        @Test
        @DisplayName("알 수 없는 ce_type 일 때 skip (envelope 정상이어도 dispatch 만 skip)")
        void unknownCeType_skip() throws Exception {
            // given — envelope 자체는 정상 JSON
            final String envelope = envelopeOf("turtle.raid.unknown.v1", Map.of());

            // when
            consumer.onRaidLifecycle(envelope, EXPECTED_SOURCE, "turtle.raid.unknown.v1");

            // then
            verify(projectionService, never()).applyCreated(any());
            verify(projectionService, never()).applyActivated(any());
            verify(projectionService, never()).applyCompleted(any());
            verify(projectionService, never()).applyCancelled(any());
        }
    }

    // ─── Negative: rethrow → DLT 정책 적용 ──────────────────────────────────────

    @Nested
    @DisplayName("Negative: rethrow 로 Kafka DLT 정책 적용")
    class RethrowForDlt {

        @Test
        @DisplayName("envelope JSON parse 실패 시 IllegalStateException rethrow")
        void invalidJsonEnvelope_rethrow() {
            // given
            final String malformedJson = "{not valid json";

            // when & then
            assertThatThrownBy(() ->
                    consumer.onRaidLifecycle(malformedJson, EXPECTED_SOURCE, "turtle.raid.created.v1"))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("envelope parse 실패");
            verify(projectionService, never()).applyCreated(any());
        }

        @Test
        @DisplayName("data 역직렬화 실패 시 IllegalStateException rethrow")
        void invalidDataFieldType_rethrow() throws Exception {
            // given — data 가 문자열인데 RaidCreatedEvent record 로 역직렬화 시도
            final Map<String, Object> envelope = Map.of(
                    "specversion", "1.0",
                    "id", UUID.randomUUID().toString(),
                    "source", EXPECTED_SOURCE,
                    "type", "turtle.raid.created.v1",
                    "data", "not-an-object"
            );
            final String envelopeJson = RaidViewConsumerTest.this.objectMapper.writeValueAsString(envelope);

            // when & then
            assertThatThrownBy(() ->
                    consumer.onRaidLifecycle(envelopeJson, EXPECTED_SOURCE, "turtle.raid.created.v1"))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("data deserialize 실패");
            verify(projectionService, never()).applyCreated(any());
        }

        @Test
        @DisplayName("projection service 가 RuntimeException 던지면 그대로 rethrow (DB 장애 시나리오)")
        void projectionServiceThrows_rethrow() throws Exception {
            // given
            final RaidCreatedEvent payload = new RaidCreatedEvent(
                    RAID_ID, "OFFICIAL", UUID.randomUUID(), NOW, NOW.plusHours(1), NOW);
            final String envelope = envelopeOf("turtle.raid.created.v1", payload);
            org.mockito.BDDMockito.willThrow(new org.springframework.dao.DataAccessResourceFailureException("db down"))
                    .given(projectionService).applyCreated(any());

            // when & then
            assertThatThrownBy(() ->
                    consumer.onRaidLifecycle(envelope, EXPECTED_SOURCE, "turtle.raid.created.v1"))
                    .isInstanceOf(org.springframework.dao.DataAccessException.class)
                    .hasMessageContaining("db down");
        }
    }

}
