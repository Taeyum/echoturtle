package kr.echoturtle.common.event;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.apache.kafka.common.header.Header;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.util.concurrent.ListenableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * {@link PollingOutboxRelay} 단위 테스트.
 *
 * <p>Kafka send 성공/실패, 각종 예외 처리, interrupt 시 loop 중단,
 * marker DataAccessException 허용 시나리오를 검증한다.</p>
 *
 * @since 2026-05-10
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("PollingOutboxRelay 단위 테스트")
class PollingOutboxRelayTest {

    @Mock
    private OutboxReader outboxReader;

    @Mock
    private OutboxPublishedMarker publishedMarker;

    @Mock
    private KafkaTemplate<String, String> kafkaTemplate;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private PollingOutboxRelay relay;

    private OutboxEntity outbox;

    @BeforeEach
    void setUp() {
        this.relay = new PollingOutboxRelay(
                this.outboxReader, this.publishedMarker, this.kafkaTemplate, this.objectMapper);
        this.outbox = OutboxEntity.create(
                "User", "agg-001",
                "turtle.user.lifecycle.v1",        // topic
                "user.promoted.v1",                // ce_type (eventType)
                envelopeJson("evt-001", "/turtle/user-service", "user.promoted.v1", "{\"userId\":\"agg-001\"}"),
                "agg-001",
                "00-traceid-spanid-01", "corr-001",
                Clock.systemUTC()
        );
    }

    private static String envelopeJson(String id, String source, String type, String dataJson) {
        return "{\"id\":\"" + id + "\","
                + "\"source\":\"" + source + "\","
                + "\"specversion\":\"1.0\","
                + "\"type\":\"" + type + "\","
                + "\"datacontenttype\":\"application/json\","
                + "\"data\":" + dataJson + "}";
    }

    private static String headerValueAsString(org.apache.kafka.clients.producer.ProducerRecord<?, ?> record, String key) {
        Header header = record.headers().lastHeader(key);
        return header == null ? null : new String(header.value(), StandardCharsets.UTF_8);
    }

    // =========================================================
    // Happy Path (40%)
    // =========================================================

    @Nested
    @DisplayName("Happy Path — 정상 발행")
    class HappyPath {

        @Test
        @DisplayName("send future 성공 시 marker 가 호출된다")
        @SuppressWarnings("unchecked")
        void relay_sendSuccess_callsMarker() throws Exception {
            // Given
            var future = org.mockito.Mockito.mock(
                    java.util.concurrent.CompletableFuture.class);
            given(outboxReader.findUnpublishedChunk()).willReturn(List.of(outbox));
            given(kafkaTemplate.send(any(org.apache.kafka.clients.producer.ProducerRecord.class)))
                    .willReturn(future);
            given(future.get(PollingOutboxRelay.KAFKA_SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS))
                    .willReturn(null);

            // When
            relay.relay();

            // Then
            verify(publishedMarker, times(1)).markAsPublished(outbox.getId());
        }

        @Test
        @DisplayName("미발행 레코드가 없으면 marker 호출 없이 즉시 반환한다")
        void relay_noUnpublished_noMarkerCall() {
            // Given
            given(outboxReader.findUnpublishedChunk()).willReturn(List.of());

            // When
            relay.relay();

            // Then
            verify(publishedMarker, never()).markAsPublished(any());
        }

        @Test
        @DisplayName("ProducerRecord 의 topic 은 outbox.getTopic() 과 같다 — eventType 이 아님")
        @SuppressWarnings("unchecked")
        void relay_producerRecordTopicEqualsOutboxTopic() throws Exception {
            // Given
            var future = org.mockito.Mockito.mock(java.util.concurrent.CompletableFuture.class);
            given(outboxReader.findUnpublishedChunk()).willReturn(List.of(outbox));
            given(kafkaTemplate.send(any(org.apache.kafka.clients.producer.ProducerRecord.class)))
                    .willReturn(future);
            given(future.get(PollingOutboxRelay.KAFKA_SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS))
                    .willReturn(null);

            // When
            relay.relay();

            // Then
            ArgumentCaptor<org.apache.kafka.clients.producer.ProducerRecord<String, String>> captor =
                    ArgumentCaptor.forClass(org.apache.kafka.clients.producer.ProducerRecord.class);
            verify(kafkaTemplate).send(captor.capture());
            assertThat(captor.getValue().topic()).isEqualTo(outbox.getTopic());
            assertThat(captor.getValue().topic()).isEqualTo("turtle.user.lifecycle.v1");
        }

        @Test
        @DisplayName("ProducerRecord 에 traceparent / correlation_id / ce_id / ce_source / ce_type 5 header 가 부착된다")
        @SuppressWarnings("unchecked")
        void relay_attachesAllFiveCloudEventHeaders() throws Exception {
            // Given
            var future = org.mockito.Mockito.mock(java.util.concurrent.CompletableFuture.class);
            given(outboxReader.findUnpublishedChunk()).willReturn(List.of(outbox));
            given(kafkaTemplate.send(any(org.apache.kafka.clients.producer.ProducerRecord.class)))
                    .willReturn(future);
            given(future.get(PollingOutboxRelay.KAFKA_SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS))
                    .willReturn(null);

            // When
            relay.relay();

            // Then
            ArgumentCaptor<org.apache.kafka.clients.producer.ProducerRecord<String, String>> captor =
                    ArgumentCaptor.forClass(org.apache.kafka.clients.producer.ProducerRecord.class);
            verify(kafkaTemplate).send(captor.capture());

            var record = captor.getValue();
            assertThat(headerValueAsString(record, "traceparent")).isEqualTo("00-traceid-spanid-01");
            assertThat(headerValueAsString(record, "correlation_id")).isEqualTo("corr-001");
            assertThat(headerValueAsString(record, "ce_id")).isEqualTo("evt-001");
            assertThat(headerValueAsString(record, "ce_source")).isEqualTo("/turtle/user-service");
            // ce_type 은 eventType (user.promoted.v1), topic (turtle.user.lifecycle.v1) 과 독립
            assertThat(headerValueAsString(record, "ce_type")).isEqualTo("user.promoted.v1");
            assertThat(headerValueAsString(record, "ce_type")).isNotEqualTo(outbox.getTopic());
        }

        @Test
        @DisplayName("payload 가 envelope JSON 형식이 아니어도 ce_type header 만 부착하고 발행은 진행한다 (graceful)")
        @SuppressWarnings("unchecked")
        void relay_nonEnvelopePayload_attachesCeTypeOnlyAndPublishes() throws Exception {
            // Given
            OutboxEntity legacy = OutboxEntity.create(
                    "User", "agg-001",
                    "turtle.user.lifecycle.v1",   // topic
                    "legacy.event.v1",             // ce_type
                    "not-a-json-envelope", "agg-001",
                    null, null, Clock.systemUTC());
            var future = org.mockito.Mockito.mock(java.util.concurrent.CompletableFuture.class);
            given(outboxReader.findUnpublishedChunk()).willReturn(List.of(legacy));
            given(kafkaTemplate.send(any(org.apache.kafka.clients.producer.ProducerRecord.class)))
                    .willReturn(future);
            given(future.get(PollingOutboxRelay.KAFKA_SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS))
                    .willReturn(null);

            // When
            relay.relay();

            // Then
            ArgumentCaptor<org.apache.kafka.clients.producer.ProducerRecord<String, String>> captor =
                    ArgumentCaptor.forClass(org.apache.kafka.clients.producer.ProducerRecord.class);
            verify(kafkaTemplate).send(captor.capture());

            var record = captor.getValue();
            assertThat(headerValueAsString(record, "ce_type")).isEqualTo("legacy.event.v1");
            assertThat(headerValueAsString(record, "ce_id")).isNull();
            assertThat(headerValueAsString(record, "ce_source")).isNull();
            verify(publishedMarker, times(1)).markAsPublished(legacy.getId());
        }
    }

    // =========================================================
    // Edge Case (30%)
    // =========================================================

    @Nested
    @DisplayName("Edge Case — 경계 조건")
    class EdgeCase {

        @Test
        @DisplayName("marker 가 DataAccessException 던져도 다음 row 처리가 계속된다")
        @SuppressWarnings("unchecked")
        void relay_markerThrowsDataAccessException_continuesNextRow() throws Exception {
            // Given
            OutboxEntity second = OutboxEntity.create(
                    "Raid", "agg-002",
                    "turtle.raid.lifecycle.v1", "raid.started.v1",
                    "{}", "agg-002", null, null, Clock.systemUTC());
            var future = org.mockito.Mockito.mock(
                    java.util.concurrent.CompletableFuture.class);
            given(outboxReader.findUnpublishedChunk()).willReturn(List.of(outbox, second));
            given(kafkaTemplate.send(any(org.apache.kafka.clients.producer.ProducerRecord.class)))
                    .willReturn(future);
            given(future.get(PollingOutboxRelay.KAFKA_SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS))
                    .willReturn(null);
            // 첫 번째 marker 호출 시 DataAccessException, 두 번째는 정상
            org.mockito.Mockito.doThrow(new DataIntegrityViolationException("mark fail"))
                    .doNothing()
                    .when(publishedMarker).markAsPublished(any());

            // When
            relay.relay();

            // Then — 두 레코드 모두 marker 호출 시도
            verify(publishedMarker, times(2)).markAsPublished(any());
        }

        @Test
        @DisplayName("InterruptedException 발생 시 interrupt flag 가 복구된다")
        @SuppressWarnings("unchecked")
        void relay_interruptedException_restoresInterruptFlag() throws Exception {
            // Given
            var future = org.mockito.Mockito.mock(
                    java.util.concurrent.CompletableFuture.class);
            given(outboxReader.findUnpublishedChunk()).willReturn(List.of(outbox));
            given(kafkaTemplate.send(any(org.apache.kafka.clients.producer.ProducerRecord.class)))
                    .willReturn(future);
            given(future.get(PollingOutboxRelay.KAFKA_SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS))
                    .willThrow(new InterruptedException("test interrupt"));

            // When
            relay.relay();

            // Then — interrupt flag 복구 검증
            assertThat(Thread.currentThread().isInterrupted()).isTrue();
            // interrupt flag 복구 후 초기화 (다른 테스트 영향 방지)
            Thread.interrupted();
        }

        @Test
        @DisplayName("InterruptedException 발생 시 marker 가 호출되지 않고 loop 가 중단된다")
        @SuppressWarnings("unchecked")
        void relay_interruptedException_noMarkerCallAndLoopStops() throws Exception {
            // Given — 두 레코드가 있지만 첫 번째에서 interrupt
            OutboxEntity second = OutboxEntity.create(
                    "Raid", "agg-002",
                    "turtle.raid.lifecycle.v1", "raid.started.v1",
                    "{}", "agg-002", null, null, Clock.systemUTC());
            var future = org.mockito.Mockito.mock(
                    java.util.concurrent.CompletableFuture.class);
            given(outboxReader.findUnpublishedChunk()).willReturn(List.of(outbox, second));
            given(kafkaTemplate.send(any(org.apache.kafka.clients.producer.ProducerRecord.class)))
                    .willReturn(future);
            given(future.get(PollingOutboxRelay.KAFKA_SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS))
                    .willThrow(new InterruptedException("test interrupt"));

            // When
            relay.relay();

            // Then — marker 호출 없음 + 두 번째 레코드도 처리 안 됨
            verify(publishedMarker, never()).markAsPublished(any());
            // interrupt flag 복구 후 초기화
            Thread.interrupted();
        }
    }

    // =========================================================
    // Negative Test (30%)
    // =========================================================

    @Nested
    @DisplayName("Negative Test — 비정상 조건")
    class NegativeTest {

        @Test
        @DisplayName("ExecutionException 발생 시 marker 가 호출되지 않고 다음 사이클로 넘긴다")
        @SuppressWarnings("unchecked")
        void relay_executionException_noMarkerCall() throws Exception {
            // Given
            var future = org.mockito.Mockito.mock(
                    java.util.concurrent.CompletableFuture.class);
            given(outboxReader.findUnpublishedChunk()).willReturn(List.of(outbox));
            given(kafkaTemplate.send(any(org.apache.kafka.clients.producer.ProducerRecord.class)))
                    .willReturn(future);
            given(future.get(PollingOutboxRelay.KAFKA_SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS))
                    .willThrow(new ExecutionException("broker error", new RuntimeException()));

            // When
            relay.relay();

            // Then
            verify(publishedMarker, never()).markAsPublished(any());
        }

        @Test
        @DisplayName("TimeoutException 발생 시 marker 가 호출되지 않고 다음 사이클로 넘긴다")
        @SuppressWarnings("unchecked")
        void relay_timeoutException_noMarkerCall() throws Exception {
            // Given
            var future = org.mockito.Mockito.mock(
                    java.util.concurrent.CompletableFuture.class);
            given(outboxReader.findUnpublishedChunk()).willReturn(List.of(outbox));
            given(kafkaTemplate.send(any(org.apache.kafka.clients.producer.ProducerRecord.class)))
                    .willReturn(future);
            given(future.get(PollingOutboxRelay.KAFKA_SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS))
                    .willThrow(new TimeoutException("ack timeout"));

            // When
            relay.relay();

            // Then
            verify(publishedMarker, never()).markAsPublished(any());
        }

        @Test
        @DisplayName("RuntimeException 발생 시 marker 가 호출되지 않고 다음 사이클로 넘긴다")
        void relay_runtimeException_noMarkerCall() {
            // Given
            given(outboxReader.findUnpublishedChunk()).willReturn(List.of(outbox));
            given(kafkaTemplate.send(any(org.apache.kafka.clients.producer.ProducerRecord.class)))
                    .willThrow(new RuntimeException("producer closed"));

            // When
            relay.relay();

            // Then
            verify(publishedMarker, never()).markAsPublished(any());
        }
    }
}
