package kr.echoturtle.monolithicapp.iot.application.port.in;

import kr.echoturtle.monolithicapp.iot.application.event.RobotStatusReceivedEvent;

/**
 * 로봇 상태 이벤트 수신 유스케이스 인터페이스.
 *
 * <p>MQTT status 토픽(retained + LWT 포함)으로부터 수신한 상태를 PostgreSQL 에 UPSERT 처리하는 계약을 정의한다.</p>
 *
 * @since 2026-05
 */
public interface ReceiveRobotStatusUseCase {

    /**
     * 로봇 상태 이벤트를 처리하여 최신 로봇 운영 상태를 갱신한다.
     *
     * @param event 수신된 로봇 상태 Spring 이벤트
     * @since 2026-05
     */
    void handle(RobotStatusReceivedEvent event);
}
