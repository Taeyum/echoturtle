package kr.echoturtle.monolithicapp.iot.application.port.out;

/**
 * 로봇 디바이스에 명령을 하향 발신하는 Outbound Port.
 *
 * <p>현재 모놀리식 단계에서는 {@code MqttRobotCommandPublisher} 가 Stub 으로 주입되어
 * 호출 시 {@link UnsupportedOperationException} 을 던진다.
 * 후속 멀티모듈 단계 (Gradle 멀티모듈) 시점에 실제 MQTT Adapter 로 교체된다.</p>
 *
 * @since 2026-05
 */
public interface RobotCommandPublisher {

    /**
     * 지정한 디바이스에 명령 페이로드를 발신한다.
     *
     * @param deviceId    대상 로봇 디바이스 식별자
     * @param commandType 명령 유형 (예: "MOVE", "COLLECT", "STOP", "RETURN")
     * @param payload     명령 페이로드 JSON 문자열
     * @throws UnsupportedOperationException 현재 모놀리식 단계 Stub 에서 호출 시
     * @since 2026-05
     */
    void publish(String deviceId, String commandType, String payload);
}
