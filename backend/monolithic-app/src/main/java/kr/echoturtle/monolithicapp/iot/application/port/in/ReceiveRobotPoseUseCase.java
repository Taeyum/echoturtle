package kr.echoturtle.monolithicapp.iot.application.port.in;

import kr.echoturtle.monolithicapp.iot.application.event.inbound.MqttRobotPoseReceivedEvent;

/**
 * 로봇 위치 이벤트 수신 유스케이스 인터페이스.
 *
 * <p>MQTT pose 토픽으로부터 수신한 위치 정보를 {@code @Async @EventListener} 비동기 처리로
 * PostgreSQL 에 UPSERT 하고 {@code RobotPositionRecordedEvent} 를 발행하는 계약을 정의한다.</p>
 *
 * @since 2026-05
 */
public interface ReceiveRobotPoseUseCase {

    /**
     * 로봇 위치 inbound 이벤트를 비동기 처리하여 최신 위치 상태를 갱신하고 recorded 이벤트를 발행한다.
     *
     * <p>pose 는 QoS 0 이므로 손실 허용. {@code @Async @EventListener} 로 실행되어
     * MQTT subscriber thread 를 즉시 해제한다.</p>
     *
     * @param event 수신된 로봇 위치 inbound 이벤트
     * @since 2026-05
     */
    void handleAsync(MqttRobotPoseReceivedEvent event);
}
