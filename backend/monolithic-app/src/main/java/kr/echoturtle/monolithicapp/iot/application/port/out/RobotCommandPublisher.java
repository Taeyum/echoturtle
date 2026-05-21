package kr.echoturtle.monolithicapp.iot.application.port.out;

import kr.echoturtle.monolithicapp.iot.adapter.out.mqtt.dto.CommandEnvelope;
import kr.echoturtle.monolithicapp.iot.adapter.out.mqtt.dto.ManualControlEnvelope;

/**
 * 로봇 디바이스에 명령/수동 제어를 MQTT 로 하향 발신하는 Outbound Port.
 *
 * <p>토픽:</p>
 * <ul>
 *   <li>{@code eco-turtle/robots/{robotId}/commands} — command envelope (10종 action)</li>
 *   <li>{@code eco-turtle/robots/{robotId}/manual-control} — manual_control envelope (조이스틱)</li>
 * </ul>
 *
 * <p>구현체: {@link kr.echoturtle.monolithicapp.iot.adapter.out.mqtt.MqttRobotCommandPublisher}.</p>
 *
 * @since 2026-05
 */
public interface RobotCommandPublisher {

    /**
     * command envelope 를 {@code eco-turtle/robots/{robotId}/commands} 로 publish.
     *
     * @param robotId  대상 로봇 식별자
     * @param envelope command_id, action 등이 포함된 envelope
     * @since 2026-05
     */
    void publishCommand(String robotId, CommandEnvelope envelope);

    /**
     * manual_control envelope 를 {@code eco-turtle/robots/{robotId}/manual-control} 로 publish.
     *
     * @param robotId  대상 로봇 식별자
     * @param envelope linear_x/angular_z 등이 포함된 envelope
     * @since 2026-05
     */
    void publishManualControl(String robotId, ManualControlEnvelope envelope);
}
