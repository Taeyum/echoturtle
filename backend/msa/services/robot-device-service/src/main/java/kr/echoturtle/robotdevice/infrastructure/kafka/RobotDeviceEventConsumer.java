package kr.echoturtle.robotdevice.infrastructure.kafka;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import kr.echoturtle.common.event.TurtleTopics;
import kr.echoturtle.robotdevice.domain.RobotDeviceTelemetryPort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

/**
 * mqtt-bridge-service 가 발행하는 로봇 상태·텔레메트리 이벤트 소비자.
 *
 * <p>소비하는 토픽: {@value TurtleTopics#ROBOT_STATUS_V1} (로봇 상태 보고)</p>
 * <p>Rule 6 ({@code KAFKA_CONSUMER_MUST_VERIFY_CE_SOURCE}) 준수: 모든 메서드가 {@code ce_source} 검증 후 진입한다.</p>
 * <p>Rule 5 ({@code NO_SELF_CONSUME}) 준수: 본 서비스가 Producer 로 사용하는 토픽과 Consumer 토픽이 다르다.</p>
 * <p>의존성 역전: {@link RobotDeviceTelemetryPort} domain Port 를 통해 Application 계층을 호출한다.</p>
 *
 * @since 2026-05-10
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RobotDeviceEventConsumer {

    /**
     * mqtt-bridge-service 의 ce_source 값 — 이 값이 아닌 이벤트는 거부한다.
     */
    private static final String EXPECTED_SOURCE_MQTT = "/turtle/mqtt-bridge-service";

    private final RobotDeviceTelemetryPort telemetryPort;
    private final ObjectMapper objectMapper;

    /**
     * 로봇 상태 보고 이벤트를 수신하여 디바이스 텔레메트리를 갱신한다.
     *
     * <p>CloudEvents {@code ce_source} 가 {@value #EXPECTED_SOURCE_MQTT} 인 경우에만 처리한다.
     * 검증 실패 시 ERROR 로그 후 건너뛴다 (at-least-once 보장 — 멱등 처리).</p>
     *
     * @param payload  CloudEvents JSON 페이로드
     * @param ceSource CloudEvents ce_source 헤더
     */
    @KafkaListener(
            topics = TurtleTopics.ROBOT_STATUS_V1,
            groupId = "robot-device-service"
    )
    public void onRobotStatus(
            @Payload final String payload,
            @Header("ce_source") final String ceSource
    ) {
        if (!EXPECTED_SOURCE_MQTT.equals(ceSource)) {
            log.error("ce_source 검증 실패 — 예상: {}, 실제: {}. 이벤트를 건너뜁니다.",
                    EXPECTED_SOURCE_MQTT, ceSource);
            return;
        }

        try {
            final JsonNode root = this.objectMapper.readTree(payload);
            final JsonNode data = root.get("data");
            if (data == null) {
                log.warn("ROBOT_STATUS_V1 data 필드 없음 — payload={}", payload);
                return;
            }

            final String serialNumber = data.path("serialNumber").asText(null);
            final double lat = data.path("lat").asDouble(0.0);
            final double lng = data.path("lng").asDouble(0.0);
            final Integer batteryPercent = data.has("batteryPercent") && !data.get("batteryPercent").isNull()
                    ? data.get("batteryPercent").asInt()
                    : null;

            if (serialNumber == null || serialNumber.isBlank()) {
                log.warn("ROBOT_STATUS_V1 serialNumber 누락 — payload={}", payload);
                return;
            }

            this.telemetryPort.updateTelemetry(serialNumber, lat, lng, batteryPercent);
            log.debug("ROBOT_STATUS_V1 처리 완료: serialNumber={}", serialNumber);

        } catch (Exception e) {
            log.error("ROBOT_STATUS_V1 처리 실패 — payload={}", payload, e);
        }
    }
}
