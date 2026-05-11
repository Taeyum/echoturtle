package kr.echoturtle.mqttbridge.domain;

import java.time.OffsetDateTime;
import java.util.Map;

/**
 * 로봇 텔레메트리 이벤트 페이로드.
 *
 * <p>MQTT {@code robot/{robotId}/telemetry} 토픽으로 수신한 JSON 을 역직렬화하여
 * CloudEvents envelope 의 data 필드로 Kafka 에 발행한다.</p>
 *
 * @param robotId    로봇 식별자
 * @param metrics    센서/운영 지표 맵 (키: 지표명, 값: 수치)
 * @param reportedAt 로봇 현지 보고 시각
 * @since 2026-05-10
 */
public record RobotTelemetryPayload(
        String robotId,
        Map<String, Object> metrics,
        OffsetDateTime reportedAt
) {}
