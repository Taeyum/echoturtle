package kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.parser;

import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.iot.error.IotErrorCode;

/**
 * MQTT topic 이 4-tier 계층 계약을 위반할 때 던진다.
 *
 * <p>topic 이 null·공백이거나, tier 수가 4가 아니거나, root 가 {@code turtle} 이 아니거나,
 * purpose 가 지원 목록에 없거나, direction 이 {@code in} 이 아닐 때 발생한다.</p>
 *
 * @since 2026-05
 */
public class UnsupportedMqttTopicException extends BusinessException {

    /**
     * topic 과 위반 사유를 포함하여 예외를 생성한다.
     *
     * @param topic  수신된 raw MQTT topic
     * @param reason 검증 실패 사유 (예: "tier-count-not-4", "root-not-turtle")
     */
    public UnsupportedMqttTopicException(final String topic, final String reason) {
        super(IotErrorCode.MQTT_TOPIC_UNSUPPORTED, "topic=" + topic + ", reason=" + reason);
    }
}
