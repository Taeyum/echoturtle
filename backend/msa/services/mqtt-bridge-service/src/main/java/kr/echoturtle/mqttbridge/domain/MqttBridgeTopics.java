package kr.echoturtle.mqttbridge.domain;

/**
 * mqtt-bridge-service 전용 Kafka topic 상수.
 *
 * <p>공통 {@code TurtleTopics} 에 아직 정의되지 않은 mqtt-bridge-service 전용 topic 을 관리한다.
 * 추후 {@code TurtleTopics} 에 합류하면 이 클래스의 상수를 제거하고 참조를 변경한다.</p>
 *
 * @since 2026-05-10
 */
public final class MqttBridgeTopics {

    private MqttBridgeTopics() {
        // 유틸리티 클래스 — 인스턴스 생성 금지
    }

    /**
     * 로봇 텔레메트리 이벤트 토픽 (로봇 → 백엔드).
     *
     * <p>MQTT {@code robot/+/telemetry} 수신 메시지를 Kafka 로 bridge 한다.</p>
     */
    public static final String ROBOT_TELEMETRY_V1 = "turtle.robot.telemetry.v1";

    /**
     * 로봇 명령 이벤트 토픽 (백엔드 → 로봇).
     *
     * <p>Kafka consume 후 MQTT {@code robot/{robotId}/command} 로 발행한다.</p>
     */
    public static final String ROBOT_COMMAND_V1 = "turtle.robot.command.v1";
}
