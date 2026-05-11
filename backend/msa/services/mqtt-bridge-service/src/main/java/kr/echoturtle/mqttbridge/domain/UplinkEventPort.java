package kr.echoturtle.mqttbridge.domain;

/**
 * MQTT 업링크 이벤트를 Kafka 로 발행하는 Port 인터페이스.
 *
 * <p>Clean Architecture Port/Adapter 패턴 — infrastructure 계층의 MQTT 핸들러가
 * application 계층에 직접 의존하지 않고 이 도메인 포트 인터페이스에만 의존한다.
 * application 계층의 {@code UplinkBridgeService} 가 이 포트를 구현한다.</p>
 *
 * @since 2026-05-10
 */
public interface UplinkEventPort {

    /**
     * 로봇 상태 페이로드를 Kafka 에 발행한다.
     *
     * @param robotId 로봇 식별자
     * @param payload 로봇 상태 페이로드
     */
    void publishRobotStatus(String robotId, RobotStatusPayload payload);

    /**
     * 로봇 텔레메트리 페이로드를 Kafka 에 발행한다.
     *
     * @param robotId 로봇 식별자
     * @param payload 로봇 텔레메트리 페이로드
     */
    void publishRobotTelemetry(String robotId, RobotTelemetryPayload payload);
}
