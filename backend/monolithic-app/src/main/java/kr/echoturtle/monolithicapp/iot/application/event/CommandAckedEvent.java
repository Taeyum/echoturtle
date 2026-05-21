package kr.echoturtle.monolithicapp.iot.application.event;

import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.CommandAckPayload;

/**
 * 명령 확인 응답 MQTT 메시지 수신 Spring 이벤트.
 *
 * <p>모놀리식 단계에서 명령 발신은 미구현이므로
 * ACK 수신은 파이프라인 검증 및 로깅 목적으로만 처리한다.</p>
 *
 * @param deviceId topic 에서 추출한 디바이스 식별자
 * @param payload  역직렬화된 IoT JSON payload
 * @since 2026-05
 */
public record CommandAckedEvent(
        String deviceId,
        CommandAckPayload payload
) {
}
