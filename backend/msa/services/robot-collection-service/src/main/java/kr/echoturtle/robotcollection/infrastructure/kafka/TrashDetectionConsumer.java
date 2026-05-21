package kr.echoturtle.robotcollection.infrastructure.kafka;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import kr.echoturtle.common.event.TurtleEventTypes;
import kr.echoturtle.common.event.TurtleTopics;
import kr.echoturtle.robotcollection.application.TrashDetectionRecorderService;
import kr.echoturtle.robotcollection.application.event.TrashDetectionDetectedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

/**
 * {@code turtle.trash.detected.v1} 토픽 Kafka Consumer.
 *
 * <p>mqtt-bridge-service 가 발행한 쓰레기 감지 이벤트를 소비하여
 * {@link TrashDetectionRecorderService#record(TrashDetectionDetectedEvent)} 에 위임한다.</p>
 *
 * <p><b>ce_source 검증</b>: ce_source 헤더가 없거나 {@link #EXPECTED_SOURCE} 와 다르면 skip 한다.
 * ArchUnit Rule 5 (NO_SELF_CONSUME), Rule 6 (KAFKA_CONSUMER_MUST_VERIFY_CE_SOURCE) 를 충족한다.</p>
 *
 * <p><b>ce_type 검증</b>: {@link TurtleEventTypes#TRASH_DETECTED_V1} 이 아니면 debug 로그 후 skip 한다.</p>
 *
 * <p><b>역직렬화 실패 처리</b>: envelope JSON parse 실패 또는 data 역직렬화 실패는
 * {@link IllegalStateException} 으로 wrap 후 rethrow 하여 Kafka {@code DefaultErrorHandler} 의
 * retry/DLT 정책이 적용되도록 한다. silent skip 금지.</p>
 *
 * <p><b>consumer group</b>: {@code robot-collection-service-trash-detection} 으로 별도 분리.
 * 기존 {@code robot-collection-service} group 과 독립 rebalance / offset 관리.</p>
 *
 * @since 2026-05-17
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TrashDetectionConsumer {

    /** 허용되는 CloudEvents source URI (mqtt-bridge-service 식별자). */
    static final String EXPECTED_SOURCE = "/turtle/mqtt-bridge-service";

    private final TrashDetectionRecorderService recorderService;
    private final ObjectMapper objectMapper;

    /**
     * 쓰레기 감지 이벤트를 수신하여 감지 기록 서비스에 위임한다.
     *
     * <p>ce_source 헤더 없음 / mismatch / unknown ce_type 이면 silent skip 한다.
     * envelope / data 역직렬화 실패는 {@link IllegalStateException} rethrow 로 DLT 정책을 적용한다.
     * deviceId 는 Kafka partition key ({@link KafkaHeaders#RECEIVED_KEY}) 로 받아
     * {@link TrashDetectionRecorderService#record(TrashDetectionDetectedEvent, String)} 에 별도 전달한다.</p>
     *
     * @param payload     CloudEvents 봉투 JSON 문자열
     * @param ceSource    CloudEvents {@code ce_source} 헤더. 헤더 부재 시 null
     * @param ceType      CloudEvents {@code ce_type} 헤더. 헤더 부재 시 null
     * @param partitionKey Kafka 메시지 partition key — mqtt-bridge 가 deviceId (robot_code) 로 set
     * @since 2026-05-17
     */
    @KafkaListener(
            topics = TurtleTopics.TRASH_DETECTED_V1,
            groupId = "robot-collection-service-trash-detection",
            autoStartup = "${robot-collection.trash-detection.consumer-enabled:false}"
    )
    public void onTrashDetected(
            @Payload final String payload,
            @Header(name = "ce_source", required = false) final String ceSource,
            @Header(name = "ce_type", required = false) final String ceType,
            @Header(name = KafkaHeaders.RECEIVED_KEY, required = false) final String partitionKey) {

        // ─── header 부재 skip ─────────────────────────────────────────────────────
        if (ceSource == null || ceType == null) {
            log.warn("ce_source 또는 ce_type 헤더 없는 메시지 skip — topic={}", TurtleTopics.TRASH_DETECTED_V1);
            return;
        }
        // ─── foreign ce_source skip ───────────────────────────────────────────────
        if (!EXPECTED_SOURCE.equals(ceSource)) {
            log.debug("foreign ce_source skip — source={}, topic={}", ceSource, TurtleTopics.TRASH_DETECTED_V1);
            return;
        }
        // ─── unknown ce_type skip ─────────────────────────────────────────────────
        if (!TurtleEventTypes.TRASH_DETECTED_V1.equals(ceType)) {
            log.debug("알 수 없는 ce_type skip — ceType={}", ceType);
            return;
        }

        // ─── envelope 파싱 (실패 시 rethrow → DLT) ───────────────────────────────
        final JsonNode envelope = this.readEnvelope(payload, ceType);
        final JsonNode data = envelope.path("data");

        // ─── data 역직렬화 (실패 시 rethrow → DLT) ───────────────────────────────
        final TrashDetectionDetectedEvent event = this.deserialize(data, ceType);

        // ─── partition key (deviceId) 검증 ────────────────────────────────────────
        if (partitionKey == null || partitionKey.isBlank()) {
            log.warn("partition key (deviceId) 없는 메시지 skip — topic={}", TurtleTopics.TRASH_DETECTED_V1);
            return;
        }

        // ─── recorder service 위임 — deviceId 는 partition key 에서 ──────────────
        this.recorderService.record(event, partitionKey);
    }

    /**
     * CloudEvents 봉투 JSON 을 파싱한다.
     *
     * <p>parse 실패는 {@link IllegalStateException} 으로 wrap 후 rethrow 하여
     * Kafka {@code DefaultErrorHandler} 의 retry/DLT 정책이 적용되도록 한다.
     * silent skip 금지.</p>
     *
     * @param payload Kafka payload JSON 문자열
     * @param ceType  CloudEvents {@code ce_type} 헤더 (로그 식별자)
     * @return 파싱된 envelope {@link JsonNode}
     * @throws IllegalStateException parse 실패 시 (Kafka DLT 로 전달)
     * @since 2026-05-17
     */
    private JsonNode readEnvelope(final String payload, final String ceType) {
        try {
            return this.objectMapper.readTree(payload);
        } catch (final Exception e) {
            log.error("trash detected envelope JSON parse 실패 — DLT 로 전달: ceType={}", ceType, e);
            throw new IllegalStateException("trash detected envelope parse 실패: ceType=" + ceType, e);
        }
    }

    /**
     * CloudEvents data 필드를 {@link TrashDetectionDetectedEvent} 로 역직렬화한다.
     *
     * <p>역직렬화 실패는 {@link IllegalStateException} 으로 wrap 후 rethrow 하여
     * Kafka {@code DefaultErrorHandler} 의 retry/DLT 정책이 적용되도록 한다.
     * silent skip 금지.</p>
     *
     * @param data   CloudEvents data 필드
     * @param ceType CloudEvents {@code ce_type} 헤더 (로그 식별자)
     * @return 역직렬화된 감지 이벤트 record
     * @throws IllegalStateException 역직렬화 실패 시 (Kafka DLT 로 전달)
     * @since 2026-05-17
     */
    private TrashDetectionDetectedEvent deserialize(final JsonNode data, final String ceType) {
        try {
            return this.objectMapper.treeToValue(data, TrashDetectionDetectedEvent.class);
        } catch (final Exception e) {
            log.error("trash detected data 역직렬화 실패 — DLT 로 전달: ceType={}", ceType, e);
            throw new IllegalStateException("trash detected data deserialize 실패: ceType=" + ceType, e);
        }
    }
}
