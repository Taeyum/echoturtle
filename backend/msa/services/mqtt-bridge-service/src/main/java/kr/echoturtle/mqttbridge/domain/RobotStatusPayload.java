package kr.echoturtle.mqttbridge.domain;

import java.time.OffsetDateTime;

/**
 * 로봇 상태 보고 이벤트 페이로드.
 *
 * <p>MQTT {@code robot/{robotId}/status} 토픽으로 수신한 JSON 을 역직렬화하여
 * CloudEvents envelope 의 data 필드로 Kafka 에 발행한다.</p>
 *
 * @param robotId        로봇 식별자
 * @param status         운영 상태 (IDLE/COLLECTING/MOVING/CHARGING/OFFLINE/ERROR)
 * @param batteryPercent 배터리 잔량 (0~100, 퍼센트)
 * @param locationLat    현재 위도 (WGS84)
 * @param locationLng    현재 경도 (WGS84)
 * @param reportedAt     로봇 현지 보고 시각
 * @since 2026-05-10
 */
public record RobotStatusPayload(
        String robotId,
        String status,
        Integer batteryPercent,
        Double locationLat,
        Double locationLng,
        OffsetDateTime reportedAt
) {}
