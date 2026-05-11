package kr.echoturtle.robotdevice.domain;

/**
 * robot-device-service 전용 Kafka topic 상수.
 *
 * <p>공통 {@code TurtleTopics} 에 아직 등록되지 않은 robot-device-service outbound 전용 topic 을
 * 관리한다. 추후 {@code TurtleTopics} 로 승격되면 본 클래스의 상수를 제거하고 참조를 변경한다.</p>
 *
 * <p><b>Inbound vs Outbound</b>:
 * <ul>
 *     <li>{@code TurtleTopics.ROBOT_STATUS_V1} — mqtt-bridge-service 가 publish 한 raw 로봇 상태를
 *         본 서비스가 consume 하여 SoR 을 갱신한다 (inbound).</li>
 *     <li>{@code RobotDeviceTopics.ROBOT_DEVICE_STATE_V1} — 본 서비스가 SoR 갱신 후
 *         도메인 이벤트로 broadcast 한다 (outbound). 외부 consumer 가 SoR 의 정합 상태 변화를
 *         구독한다. inbound topic 과 분리하여 NO_SELF_CONSUME 룰을 만족한다.</li>
 * </ul>
 *
 * @since 2026-05-11
 */
public final class RobotDeviceTopics {

    private RobotDeviceTopics() {
        // 유틸리티 클래스 — 인스턴스 생성 금지
    }

    /**
     * 로봇 디바이스 도메인 상태 변경 broadcast 토픽 (robot-device-service → 외부 consumer).
     *
     * <p>등록 / 상태 전환 이벤트의 SoR 정합 결과를 발행한다. mqtt-bridge 가 발행하는
     * {@code TurtleTopics.ROBOT_STATUS_V1} (raw input) 과 의도적으로 분리되어 있으며,
     * 본 서비스 자체 consumer 가 같은 topic 을 구독하지 않도록 보장한다.</p>
     */
    public static final String ROBOT_DEVICE_STATE_V1 = "turtle.robot-device.state.v1";
}
