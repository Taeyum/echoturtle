package kr.echoturtle.monolithicapp.iot.application.event;

import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.RobotPosePayload;

/**
 * 로봇 위치 MQTT 메시지 수신 Spring 이벤트.
 *
 * <p>pose 토픽은 QoS 0 — 이벤트 유실 허용. 1초 후 다음 frame 이 자연 갱신한다.</p>
 *
 * @param deviceId topic 에서 추출한 디바이스 식별자
 * @param payload  역직렬화된 IoT JSON payload
 * @since 2026-05
 */
public record RobotPoseReceivedEvent(
        String deviceId,
        RobotPosePayload payload
) {
}
