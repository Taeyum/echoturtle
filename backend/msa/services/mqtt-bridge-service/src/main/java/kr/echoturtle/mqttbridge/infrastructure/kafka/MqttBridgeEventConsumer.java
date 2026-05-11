package kr.echoturtle.mqttbridge.infrastructure.kafka;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.Set;
import kr.echoturtle.mqttbridge.domain.DownlinkCommandPort;
import kr.echoturtle.mqttbridge.domain.MqttBridgeTopics;
import kr.echoturtle.mqttbridge.domain.RobotCommandPayload;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

/**
 * 로봇 명령 이벤트를 Kafka 에서 소비하여 MQTT 로 전달하는 컨슈머.
 *
 * <p>Kafka {@code turtle.robot.command.v1} 토픽에서 명령 이벤트를 consume 하여
 * MQTT {@code robot/{robotId}/command} 토픽으로 발행한다.
 * CloudEvents {@code ce_source} 헤더를 반드시 검증하여 이벤트 위조를 방지한다.</p>
 *
 * <p>idempotency: 동일 이벤트 ID 의 중복 수신은 상위 서비스가 보장하며,
 * 본 서비스는 MQTT publish 멱등성을 로봇 펌웨어 레벨에서 처리한다.</p>
 *
 * @since 2026-05-10
 */
@Slf4j
@Component
public class MqttBridgeEventConsumer {

    /** 허용된 ce_source 발원지 집합 — 명령은 robot-device-service 만 허용한다. */
    private static final Set<String> ALLOWED_SOURCES = Set.of(
            "/turtle/robot-device-service"
    );

    private final DownlinkCommandPort downlinkBridgeService;
    private final ObjectMapper objectMapper;
    private final Counter ceSourceMismatchCounter;

    /**
     * MqttBridgeEventConsumer 를 생성한다.
     *
     * @param downlinkCommandPort 다운링크 명령 포트
     * @param objectMapper          JSON 역직렬화용 ObjectMapper
     * @param meterRegistry         Prometheus 메트릭 레지스트리
     */
    public MqttBridgeEventConsumer(
            final DownlinkCommandPort downlinkCommandPort,
            final ObjectMapper objectMapper,
            final MeterRegistry meterRegistry) {
        this.downlinkBridgeService = downlinkCommandPort;
        this.objectMapper = objectMapper;
        this.ceSourceMismatchCounter = Counter.builder("event_source_mismatch_total")
                .tag("consumer", "MqttBridgeEventConsumer")
                .description("ce_source 불일치로 거부된 이벤트 수")
                .register(meterRegistry);
    }

    /**
     * 로봇 명령 이벤트를 consume 하여 MQTT 다운링크로 전달한다.
     *
     * <p>{@code ce_source} 헤더를 검증하여 허용된 발원지 ({@code /turtle/robot-device-service}) 인지
     * 확인한다. 불일치 시 {@code event_source_mismatch_total} 메트릭을 증가시키고 이벤트를 무시한다.</p>
     *
     * @param payload   Kafka 메시지 페이로드 (CloudEventEnvelope JSON)
     * @param ceSource  CloudEvents source 헤더 값
     */
    @KafkaListener(topics = MqttBridgeTopics.ROBOT_COMMAND_V1, groupId = "mqtt-bridge-service")
    public void onRobotCommand(
            @Payload final String payload,
            @Header("ce_source") final String ceSource) {

        if (!ALLOWED_SOURCES.contains(ceSource)) {
            this.ceSourceMismatchCounter.increment();
            log.error("ce_source 검증 실패 — 허용되지 않은 발원지: ce_source={}, topic={}",
                    ceSource, MqttBridgeTopics.ROBOT_COMMAND_V1);
            return;
        }

        try {
            RobotCommandPayload command = parseCommandPayload(payload);
            this.downlinkBridgeService.sendCommandToRobot(command);
        } catch (Exception e) {
            log.error("로봇 명령 이벤트 처리 실패: ce_source={}, error={}", ceSource, e.getMessage(), e);
        }
    }

    private RobotCommandPayload parseCommandPayload(final String payload) throws Exception {
        // CloudEventEnvelope JSON 에서 data 필드를 RobotCommandPayload 로 역직렬화한다
        var tree = this.objectMapper.readTree(payload);
        var dataNode = tree.get("data");
        if (dataNode == null) {
            throw new IllegalArgumentException("CloudEventEnvelope data 필드가 없습니다");
        }
        return this.objectMapper.treeToValue(dataNode, RobotCommandPayload.class);
    }
}
