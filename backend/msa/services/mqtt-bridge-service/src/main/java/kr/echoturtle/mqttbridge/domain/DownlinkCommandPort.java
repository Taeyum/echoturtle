package kr.echoturtle.mqttbridge.domain;

/**
 * MQTT 다운링크 명령을 발행하는 Port 인터페이스.
 *
 * <p>Clean Architecture Port/Adapter 패턴 — infrastructure 계층의 Kafka Consumer 가
 * application 계층에 직접 의존하지 않고 이 도메인 포트 인터페이스에만 의존한다.
 * application 계층의 {@code DownlinkBridgeService} 가 이 포트를 구현한다.</p>
 *
 * @since 2026-05-10
 */
public interface DownlinkCommandPort {

    /**
     * 로봇 명령을 MQTT 다운링크로 전달한다.
     *
     * @param command 로봇 명령 페이로드
     */
    void sendCommandToRobot(RobotCommandPayload command);
}
