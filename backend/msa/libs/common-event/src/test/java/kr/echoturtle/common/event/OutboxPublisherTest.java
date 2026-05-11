package kr.echoturtle.common.event;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * {@link OutboxPublisher} 단위 테스트.
 *
 * <p>Clock 주입을 통한 {@code createdAt} 고정 시각 검증, 직렬화 실패 시 예외 전파,
 * {@link OutboxRepository#save} 호출 검증을 수행한다.</p>
 *
 * @since 2026-05-10
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("OutboxPublisher 단위 테스트")
class OutboxPublisherTest {

    @Mock
    private OutboxRepository outboxRepository;

    @Mock
    private Clock clock;

    private ObjectMapper objectMapper;

    private OutboxPublisher publisher;

    private static final Instant FIXED_INSTANT = Instant.parse("2026-05-10T10:00:00Z");
    private static final OffsetDateTime FIXED_TIME =
            OffsetDateTime.ofInstant(FIXED_INSTANT, ZoneOffset.UTC);

    private CloudEventEnvelope envelope;

    @BeforeEach
    void setUp() {
        given(clock.getZone()).willReturn(ZoneOffset.UTC);
        given(clock.instant()).willReturn(FIXED_INSTANT);
        this.objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
        this.publisher = new OutboxPublisher(outboxRepository, objectMapper, clock);
        this.envelope = CloudEventEnvelope.of(
                UUID.randomUUID().toString(),
                "/turtle/user",
                "user.promoted.v1",
                FIXED_TIME,
                "{\"userId\":\"agg-001\"}"
        );
    }

    // =========================================================
    // Happy Path (40%)
    // =========================================================

    @Nested
    @DisplayName("Happy Path — 정상 발행")
    class HappyPath {

        @Test
        @DisplayName("7인자 publish — topic 과 ce_type 이 독립적으로 OutboxEntity 에 저장된다")
        void publish_withTopic_savesBothTopicAndEventType() {
            // Given
            ArgumentCaptor<OutboxEntity> captor = ArgumentCaptor.forClass(OutboxEntity.class);
            final String topic = "turtle.raid.lifecycle.v1";

            // When
            publisher.publish(
                    "Raid", "agg-raid-001", topic, envelope,
                    "agg-raid-001", "traceparent-value", "corr-001"
            );

            // Then
            verify(outboxRepository).save(captor.capture());
            OutboxEntity saved = captor.getValue();
            assertThat(saved.getAggregateType()).isEqualTo("Raid");
            assertThat(saved.getAggregateId()).isEqualTo("agg-raid-001");
            assertThat(saved.getTopic()).isEqualTo(topic);
            assertThat(saved.getEventType()).isEqualTo("user.promoted.v1");
            assertThat(saved.getPartitionKey()).isEqualTo("agg-raid-001");
            assertThat(saved.getTraceparent()).isEqualTo("traceparent-value");
            assertThat(saved.getCorrelationId()).isEqualTo("corr-001");
        }

        @Test
        @DisplayName("6인자 publish (legacy) — envelope.type() 이 topic 과 eventType 에 모두 저장된다")
        void publish_legacySignature_savesEnvelopeTypeAsTopic() {
            // Given
            ArgumentCaptor<OutboxEntity> captor = ArgumentCaptor.forClass(OutboxEntity.class);

            // When
            publisher.publish(
                    "User", "agg-001", envelope,
                    "agg-001", "traceparent-value", "corr-001"
            );

            // Then
            verify(outboxRepository).save(captor.capture());
            OutboxEntity saved = captor.getValue();
            assertThat(saved.getAggregateType()).isEqualTo("User");
            assertThat(saved.getAggregateId()).isEqualTo("agg-001");
            assertThat(saved.getTopic()).isEqualTo(envelope.type());
            assertThat(saved.getEventType()).isEqualTo("user.promoted.v1");
            assertThat(saved.getPartitionKey()).isEqualTo("agg-001");
            assertThat(saved.getTraceparent()).isEqualTo("traceparent-value");
            assertThat(saved.getCorrelationId()).isEqualTo("corr-001");
        }

        @Test
        @DisplayName("Clock 주입으로 createdAt 시각이 고정된다")
        void publish_usesInjectedClockForCreatedAt() {
            // Given
            ArgumentCaptor<OutboxEntity> captor = ArgumentCaptor.forClass(OutboxEntity.class);

            // When
            publisher.publish(
                    "User", "agg-001", envelope,
                    "agg-001", null, null
            );

            // Then
            verify(outboxRepository).save(captor.capture());
            assertThat(captor.getValue().getCreatedAt()).isEqualTo(FIXED_TIME);
        }

        @Test
        @DisplayName("traceparent / correlationId null 허용 — 정상 저장된다")
        void publish_nullTraceparentAndCorrelationId_savesEntity() {
            // When
            publisher.publish("User", "agg-001", envelope, "agg-001", null, null);

            // Then
            verify(outboxRepository).save(any(OutboxEntity.class));
        }
    }

    // =========================================================
    // Edge Case (30%)
    // =========================================================

    @Nested
    @DisplayName("Edge Case — 경계 조건")
    class EdgeCase {

        @Test
        @DisplayName("7인자 publish — topic 과 ce_type 이 다를 때 각각 독립 저장된다")
        void publish_withTopic_topicAndEventTypeAreIndependent() {
            // Given
            ArgumentCaptor<OutboxEntity> captor = ArgumentCaptor.forClass(OutboxEntity.class);
            final String topic = "turtle.raid.lifecycle.v1";
            // envelope.type() 은 "user.promoted.v1" — topic 과 의도적으로 다른 값

            // When
            publisher.publish("Raid", "agg-001", topic, envelope, "agg-001", null, null);

            // Then
            verify(outboxRepository).save(captor.capture());
            assertThat(captor.getValue().getTopic()).isEqualTo(topic);
            assertThat(captor.getValue().getEventType()).isEqualTo(envelope.type());
            assertThat(captor.getValue().getTopic()).isNotEqualTo(captor.getValue().getEventType());
        }

        @Test
        @DisplayName("6인자 publish (legacy) — payload 에 이벤트 유형이 올바르게 매핑된다")
        void publish_legacySignature_eventTypeFromEnvelope_matchesEntityEventType() {
            // Given
            ArgumentCaptor<OutboxEntity> captor = ArgumentCaptor.forClass(OutboxEntity.class);

            // When
            publisher.publish("User", "agg-001", envelope, "agg-001", null, null);

            // Then
            verify(outboxRepository).save(captor.capture());
            assertThat(captor.getValue().getEventType()).isEqualTo(envelope.type());
        }
    }

    // =========================================================
    // Negative Test (30%)
    // =========================================================

    @Nested
    @DisplayName("Negative Test — 비정상 조건")
    class NegativeTest {

        @Test
        @DisplayName("직렬화 불가 envelope 은 IllegalArgumentException 이 발생하고 save 가 호출되지 않는다")
        void publish_unserializableEnvelope_throwsIllegalArgumentException() throws Exception {
            // Given — mock ObjectMapper 가 JsonProcessingException 을 던지도록 구성
            ObjectMapper mockMapper = org.mockito.Mockito.mock(ObjectMapper.class);
            given(mockMapper.writeValueAsString(any()))
                    .willThrow(new com.fasterxml.jackson.core.JsonProcessingException("mock-error") {});
            OutboxPublisher failPublisher = new OutboxPublisher(outboxRepository, mockMapper, clock);

            // When / Then
            assertThatThrownBy(() ->
                    failPublisher.publish("User", "agg-001", envelope, "agg-001", null, null))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("CloudEventEnvelope 직렬화 실패");

            verify(outboxRepository, never()).save(any());
        }
    }
}
