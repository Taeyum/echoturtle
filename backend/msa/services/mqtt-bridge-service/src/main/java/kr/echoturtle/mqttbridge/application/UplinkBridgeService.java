package kr.echoturtle.mqttbridge.application;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Set;
import java.util.UUID;
import kr.echoturtle.common.event.CloudEventEnvelope;
import kr.echoturtle.common.event.TurtleEventTypes;
import kr.echoturtle.common.event.TurtleTopics;
import kr.echoturtle.common.event.payload.TrashDetectionPayload;
import kr.echoturtle.common.event.payload.TrashDetectionValidationResult;
import kr.echoturtle.common.event.payload.ValidationError;
import kr.echoturtle.common.event.envelope.MqttEnvelope;
import kr.echoturtle.mqttbridge.domain.MqttBridgeTopics;
import kr.echoturtle.mqttbridge.domain.RobotStatusPayload;
import kr.echoturtle.mqttbridge.domain.RobotTelemetryPayload;
import kr.echoturtle.mqttbridge.domain.UplinkEventPort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.stereotype.Service;

/**
 * MQTT 업링크 메시지를 Kafka 이벤트로 변환하여 발행하는 서비스.
 *
 * <p>로봇이 MQTT 로 전송한 상태/텔레메트리/쓰레기감지 메시지를 CloudEvents 1.0 envelope 으로 래핑하여
 * Kafka 토픽에 발행한다. mqtt-bridge-service 는 DB 가 없으므로 Outbox 패턴 대신
 * {@link KafkaTemplate} 을 직접 사용하여 at-least-once 발행을 수행한다.</p>
 *
 * <p>발행 실패 시 상위 MQTT 메시지 핸들러에서 재시도하거나 로그를 남긴다.
 * Consumer 는 CloudEvent {@code id} 기반 idempotency 를 구현해야 한다.</p>
 *
 * @since 2026-05-10
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UplinkBridgeService implements UplinkEventPort {

    /** CloudEvents source 식별자. */
    private static final String CE_SOURCE = "/turtle/mqtt-bridge-service";

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final Validator validator;

    @Value("${echoturtle.mqtt-bridge.trash-detection.kafka-publish-enabled:false}")
    private boolean trashDetectionKafkaPublishEnabled;

    /**
     * 로봇 상태 페이로드를 Kafka 에 발행한다.
     *
     * <p>MQTT 토픽 {@code robot/{robotId}/status} 수신 메시지를
     * {@code turtle.robot.status.v1} Kafka 토픽으로 bridge 한다.</p>
     *
     * @param robotId 로봇 식별자
     * @param payload 로봇 상태 페이로드
     */
    public void publishRobotStatus(final String robotId, final RobotStatusPayload payload) {
        CloudEventEnvelope envelope = CloudEventEnvelope.of(
                UUID.randomUUID().toString(),
                CE_SOURCE,
                "robot.status.reported.v1",
                OffsetDateTime.now(this.clock),
                payload
        );
        send(TurtleTopics.ROBOT_STATUS_V1, robotId, envelope);
    }

    /**
     * 로봇 텔레메트리 페이로드를 Kafka 에 발행한다.
     *
     * <p>MQTT 토픽 {@code robot/{robotId}/telemetry} 수신 메시지를
     * {@code turtle.robot.telemetry.v1} Kafka 토픽으로 bridge 한다.</p>
     *
     * @param robotId 로봇 식별자
     * @param payload 로봇 텔레메트리 페이로드
     */
    public void publishRobotTelemetry(final String robotId, final RobotTelemetryPayload payload) {
        CloudEventEnvelope envelope = CloudEventEnvelope.of(
                UUID.randomUUID().toString(),
                CE_SOURCE,
                "robot.telemetry.reported.v1",
                OffsetDateTime.now(this.clock),
                payload
        );
        send(MqttBridgeTopics.ROBOT_TELEMETRY_V1, robotId, envelope);
    }

    /**
     * 쓰레기 감지 페이로드를 Kafka 에 발행한다.
     *
     * <p>MQTT envelope 의 {@code data} Map 을 {@link TrashDetectionPayload} 로 역직렬화하고
     * {@link TrashDetectionValidationResult} 로 class_id ↔ class_name 정합성을 검증한다.
     * 역직렬화 또는 검증 실패 시 로그만 남기고 발행하지 않는다.
     * feature flag {@code echoturtle.mqtt-bridge.trash-detection.kafka-publish-enabled} 가
     * {@code false} 이면 즉시 반환한다.</p>
     *
     * @param deviceId     감지를 수행한 로봇(디바이스) 식별자
     * @param mqttEnvelope 수신된 MqttEnvelope (type="trash_detected")
     */
    public void publishTrashDetection(final String deviceId, final MqttEnvelope mqttEnvelope) {
        if (!this.trashDetectionKafkaPublishEnabled) {
            log.debug("trash-detection Kafka 발행 비활성화: deviceId={}", deviceId);
            return;
        }

        final TrashDetectionPayload payload;
        try {
            payload = this.objectMapper.convertValue(mqttEnvelope.data(), TrashDetectionPayload.class);
        } catch (IllegalArgumentException e) {
            log.warn("trash-detection payload 역직렬화 실패: deviceId={} messageId={} error={}",
                    deviceId, mqttEnvelope.messageId(), e.getMessage());
            return;
        }

        final Set<ConstraintViolation<TrashDetectionPayload>> violations = this.validator.validate(payload);
        if (!violations.isEmpty()) {
            final ConstraintViolation<TrashDetectionPayload> first = violations.iterator().next();
            log.warn("trash-detection payload constraint 위반: deviceId={} messageId={} path={} message={}",
                    deviceId, mqttEnvelope.messageId(), first.getPropertyPath(), first.getMessage());
            return;
        }

        final TrashDetectionValidationResult validationResult = payload.validateClassNameConsistency();
        validationResult.fold(
                valid -> {
                    CloudEventEnvelope envelope = CloudEventEnvelope.of(
                            UUID.randomUUID().toString(),
                            CE_SOURCE,
                            TurtleEventTypes.TRASH_DETECTED_V1,
                            OffsetDateTime.now(this.clock),
                            valid.payload()
                    );
                    send(TurtleTopics.TRASH_DETECTED_V1, deviceId, envelope);
                },
                failure -> log.warn(
                        "trash-detection payload 검증 실패: deviceId={} messageId={} error={} message={}",
                        deviceId, mqttEnvelope.messageId(), failure.error(), failure.message()
                )
        );
    }

    /**
     * CloudEvents Kafka Binding 1.0 (Structured-mode 변형) 형태로 Kafka 메시지를 전송한다.
     *
     * <p>JSON payload 안에 envelope 필드 (id/source/type) 가 모두 포함되지만, downstream consumer 가
     * {@code @Header("ce_source")} 등으로 envelope 검증을 수행할 수 있도록 동일 값을 Kafka header
     * 에도 함께 부착한다.</p>
     */
    private void send(final String topic, final String partitionKey, final CloudEventEnvelope envelope) {
        try {
            final String json = this.objectMapper.writeValueAsString(envelope);
            final Message<String> message = MessageBuilder.withPayload(json)
                .setHeader(KafkaHeaders.TOPIC, topic)
                .setHeader(KafkaHeaders.KEY, partitionKey)
                .setHeader("ce_source", envelope.source())
                .setHeader("ce_type", envelope.type())
                .setHeader("ce_id", envelope.id())
                .build();
            this.kafkaTemplate.send(message)
                .whenComplete((result, ex) -> {
                    if (ex != null) {
                        log.warn("Kafka 발행 실패: topic={}, key={}, error={}",
                                topic, partitionKey, ex.getMessage());
                    } else {
                        log.debug("Kafka 발행 성공: topic={}, offset={}",
                                topic, result.getRecordMetadata().offset());
                    }
                });
        } catch (JsonProcessingException e) {
            log.error("CloudEventEnvelope 직렬화 실패: topic={}, key={}", topic, partitionKey, e);
        }
    }
}
