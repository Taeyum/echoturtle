package kr.echoturtle.mqttbridge.domain;

/**
 * mqtt-bridge-service 전용 Kafka 및 MQTT topic 상수.
 *
 * <p>공통 {@code TurtleTopics} 에 아직 정의되지 않은 mqtt-bridge-service 전용 topic 을 관리한다.
 * 추후 {@code TurtleTopics} 에 합류하면 이 클래스의 상수를 제거하고 참조를 변경한다.</p>
 *
 * <p><b>MQTT topic 명명 규칙</b>:
 * <ul>
 *   <li>다운링크 패턴 ({@code MQTT_*_PATTERN}): {@code String.format()} 파라미터로 robotId 를 대입한다.</li>
 *   <li>업링크 구독 패턴 ({@code MQTT_UPLINK_*}): MQTT 와일드카드 {@code +} 를 포함하는 subscribe 패턴이다.
 *       application.yml 의 {@code mqtt.topics.uplink} 목록과 정합을 유지한다.</li>
 * </ul>
 * </p>
 *
 * @since 2026-05-10
 */
public final class MqttBridgeTopics {

    private MqttBridgeTopics() {
        // 유틸리티 클래스 — 인스턴스 생성 금지
    }

    // ─── Kafka topic 상수 ────────────────────────────────────────────────────────

    /**
     * 로봇 텔레메트리 이벤트 토픽 (로봇 → 백엔드).
     *
     * <p>MQTT {@code robot/+/telemetry} 수신 메시지를 Kafka 로 bridge 한다.</p>
     */
    public static final String ROBOT_TELEMETRY_V1 = "turtle.robot.telemetry.v1";

    /**
     * 로봇 명령 이벤트 토픽 (백엔드 → 로봇).
     *
     * <p>Kafka consume 후 MQTT {@code eco-turtle/robots/{robotId}/commands} 로 발행한다.</p>
     */
    public static final String ROBOT_COMMAND_V1 = "turtle.robot.command.v1";

    // ─── MQTT 다운링크 topic 패턴 ─────────────────────────────────────────────────

    /**
     * 로봇 명령 다운링크 MQTT topic 패턴.
     *
     * <p>Jetson(embedded) 이 이 topic 을 구독하므로 문자열 변경 시 embedded 팀과 반드시 협의해야 한다.
     * {@code robotId} 자리에 {@code String.format} 으로 실제 로봇 식별자를 대입한다.</p>
     *
     * <p>사용 예: {@code String.format(MqttBridgeTopics.MQTT_ROBOT_COMMANDS_PATTERN, command.robotId())}</p>
     */
    public static final String MQTT_ROBOT_COMMANDS_PATTERN = "eco-turtle/robots/%s/commands";

    /**
     * 로봇 수동 제어 다운링크 MQTT topic 패턴.
     *
     * <p>현재 미사용 (Issue #432 follow-up scope). 상수만 선언하여 embedded contract 를 문서화한다.
     * {@code robotId} 자리에 {@code String.format} 으로 실제 로봇 식별자를 대입한다.</p>
     */
    public static final String MQTT_ROBOT_MANUAL_CONTROL_PATTERN = "eco-turtle/robots/%s/manual-control";

    // ─── MQTT 업링크 구독 패턴 ────────────────────────────────────────────────────

    /**
     * 로봇 상태 업링크 MQTT 구독 패턴.
     *
     * <p>MQTT 와일드카드 {@code +} 를 포함하며, 모든 로봇의 status 메시지를 수신한다.
     * application.yml {@code mqtt.topics.uplink[0]} 과 정합을 유지한다.</p>
     */
    public static final String MQTT_UPLINK_ROBOTS_STATUS = "eco-turtle/robots/+/status";

    /**
     * 로봇 이벤트 업링크 MQTT 구독 패턴.
     *
     * <p>MQTT 와일드카드 {@code +} 를 포함하며, 모든 로봇의 events 메시지를 수신한다.
     * application.yml {@code mqtt.topics.uplink[1]} 과 정합을 유지한다.</p>
     */
    public static final String MQTT_UPLINK_ROBOTS_EVENTS = "eco-turtle/robots/+/events";

    /**
     * 로봇 에러 업링크 MQTT 구독 패턴.
     *
     * <p>MQTT 와일드카드 {@code +} 를 포함하며, 모든 로봇의 errors 메시지를 수신한다.
     * application.yml {@code mqtt.topics.uplink[2]} 과 정합을 유지한다.</p>
     */
    public static final String MQTT_UPLINK_ROBOTS_ERRORS = "eco-turtle/robots/+/errors";

    /**
     * 쓰레기통 상태 업링크 MQTT 구독 패턴.
     *
     * <p>MQTT 와일드카드 {@code +} 를 포함하며, 모든 bin 의 status 메시지를 수신한다.
     * application.yml {@code mqtt.topics.uplink[3]} 과 정합을 유지한다.</p>
     */
    public static final String MQTT_UPLINK_BINS_STATUS = "eco-turtle/bins/+/status";

    /**
     * 쓰레기통 이벤트 업링크 MQTT 구독 패턴.
     *
     * <p>MQTT 와일드카드 {@code +} 를 포함하며, 모든 bin 의 events 메시지를 수신한다.
     * application.yml {@code mqtt.topics.uplink[4]} 과 정합을 유지한다.</p>
     */
    public static final String MQTT_UPLINK_BINS_EVENTS = "eco-turtle/bins/+/events";
}
