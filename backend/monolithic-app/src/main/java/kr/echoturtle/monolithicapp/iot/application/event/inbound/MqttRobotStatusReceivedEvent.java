package kr.echoturtle.monolithicapp.iot.application.event.inbound;

import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.RobotStatusPayload;

/**
 * MQTT status 토픽 수신 인바운드 이벤트 — 이 이벤트는 신규 2계층 분리 구조에서 참조 용도로만 사용한다.
 *
 * <p>status 는 sync path 로 처리되므로 Dispatcher 가 직접 ReceiveRobotStatusService 를 호출한다.
 * 이 이벤트는 미래 확장 또는 테스트 목적으로만 사용한다.</p>
 *
 * @param deviceId topic 에서 추출한 디바이스 식별자
 * @param payload  역직렬화된 IoT JSON payload (DTO 포함)
 * @since 2026-05
 */
public record MqttRobotStatusReceivedEvent(
        String deviceId,
        RobotStatusPayload payload
) {
}
