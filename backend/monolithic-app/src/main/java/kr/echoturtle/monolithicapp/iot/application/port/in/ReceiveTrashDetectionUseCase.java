package kr.echoturtle.monolithicapp.iot.application.port.in;

import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.TrashDetectionPayload;

/**
 * 쓰레기 검출 이벤트 수신 유스케이스 인터페이스.
 *
 * <p>MQTT sensor 토픽으로부터 수신한 payload 를 동기 트랜잭션으로 저장하고,
 * PG commit 직후 {@code TrashDetectionRecordedEvent} 를 발행하는 계약을 정의한다.</p>
 *
 * @since 2026-05
 */
public interface ReceiveTrashDetectionUseCase {

    /**
     * 쓰레기 검출 payload 를 동기 처리하여 도메인 상태를 저장하고 recorded 이벤트를 발행한다.
     *
     * <p>{@code trash_id} UNIQUE constraint 로 at-least-once 중복 수신을 dedup 처리한다.
     * dedup 시에는 recorded 이벤트를 발행하지 않는다.</p>
     *
     * @param deviceId topic 에서 추출한 디바이스 식별자
     * @param payload  역직렬화 및 검증 완료된 IoT JSON payload
     * @since 2026-05
     */
    void handle(String deviceId, TrashDetectionPayload payload);
}
