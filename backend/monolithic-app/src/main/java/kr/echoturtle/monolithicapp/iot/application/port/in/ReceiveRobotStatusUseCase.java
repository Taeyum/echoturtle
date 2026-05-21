package kr.echoturtle.monolithicapp.iot.application.port.in;

import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.RobotStatusPayload;

/**
 * 로봇 상태 이벤트 수신 유스케이스 인터페이스.
 *
 * <p>MQTT status 토픽(retained + LWT 포함)으로부터 수신한 payload 를 동기 트랜잭션으로 UPSERT 처리하고,
 * PG commit 직후 {@code RobotStatusRecordedEvent} 를 발행하는 계약을 정의한다.</p>
 *
 * @since 2026-05
 */
public interface ReceiveRobotStatusUseCase {

    /**
     * 로봇 상태 payload 를 동기 처리하여 최신 운영 상태를 갱신하고 recorded 이벤트를 발행한다.
     *
     * <p>DISCONNECTED/LWT 는 {@code statusOrderedAt = receivedAt} 으로 설정한다.
     * stale guard 가 적용되어 역전된 시각의 메시지는 UPDATE 를 생략한다.</p>
     *
     * @param deviceId topic 에서 추출한 디바이스 식별자
     * @param payload  역직렬화 및 검증 완료된 IoT JSON payload
     * @since 2026-05
     */
    void handle(String deviceId, RobotStatusPayload payload);
}
