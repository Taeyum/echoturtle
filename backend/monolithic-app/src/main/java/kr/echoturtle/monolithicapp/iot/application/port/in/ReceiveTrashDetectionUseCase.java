package kr.echoturtle.monolithicapp.iot.application.port.in;

import kr.echoturtle.monolithicapp.iot.application.event.TrashDetectedEvent;

/**
 * 쓰레기 검출 이벤트 수신 유스케이스 인터페이스.
 *
 * <p>MQTT sensor 토픽으로부터 수신한 이벤트를 도메인 상태로 변환하여 저장하는 계약을 정의한다.</p>
 *
 * @since 2026-05
 */
public interface ReceiveTrashDetectionUseCase {

    /**
     * 쓰레기 검출 이벤트를 처리하여 도메인 상태를 저장한다.
     *
     * <p>{@code trash_id} UNIQUE constraint 로 at-least-once 중복 수신을 dedup 처리한다.</p>
     *
     * @param event 수신된 쓰레기 검출 Spring 이벤트
     * @since 2026-05
     */
    void handle(TrashDetectedEvent event);
}
