package kr.echoturtle.monolithicapp.iot.application.event;

import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.RobotStatusPayload;

/**
 * 로봇 상태 MQTT 메시지 수신 Spring 이벤트.
 *
 * <p>status 토픽은 retained + LWT.
 * {@code DISCONNECTED} 상태는 broker 가 keepalive 만료 시 자동 발행한다.</p>
 *
 * @param deviceId topic 에서 추출한 디바이스 식별자
 * @param payload  역직렬화된 IoT JSON payload
 * @since 2026-05
 */
public record RobotStatusReceivedEvent(
        String deviceId,
        RobotStatusPayload payload
) {
}
