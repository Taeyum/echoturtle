package kr.echoturtle.monolithicapp.iot.application.port.in;

import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.CommandAckPayload;

/**
 * 명령 ACK 이벤트 수신 유스케이스 인터페이스.
 *
 * <p>MQTT ack 토픽으로부터 수신한 payload 를 동기 트랜잭션으로 저장하고,
 * PG commit 직후 {@code RobotCommandAckRecordedEvent} 를 발행하는 계약을 정의한다.</p>
 *
 * @since 2026-05
 */
public interface ReceiveCommandAckUseCase {

    /**
     * 명령 확인 응답 payload 를 동기 처리하여 PG 에 저장하고 recorded 이벤트를 발행한다.
     *
     * <p>{@code command_id} UNIQUE constraint 로 at-least-once 중복 수신을 dedup 처리한다.
     * dedup 시에는 recorded 이벤트를 발행하지 않는다.</p>
     *
     * @param deviceId topic 에서 추출한 디바이스 식별자
     * @param payload  역직렬화 및 검증 완료된 IoT JSON payload
     * @since 2026-05
     */
    void handle(String deviceId, CommandAckPayload payload);
}
