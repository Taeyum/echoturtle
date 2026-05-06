package kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.decoder;

import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.error.InvalidReason;
import kr.echoturtle.monolithicapp.iot.error.IotErrorCode;
import lombok.Getter;

/**
 * MQTT payload 역직렬화 또는 bean validation 실패 시 던진다.
 *
 * <p>실패 사유는 {@link InvalidReason} 으로 분류되며, 메트릭 레이블 집계에 활용된다.</p>
 *
 * @since 2026-05
 */
@Getter
public class InvalidMqttPayloadException extends BusinessException {

    private final InvalidReason reason;

    /**
     * 실패 사유와 상세 메시지를 포함하여 예외를 생성한다.
     *
     * @param reason  payload 위반 분류
     * @param detail  로그에 남길 상세 설명
     */
    public InvalidMqttPayloadException(final InvalidReason reason, final String detail) {
        super(IotErrorCode.MQTT_PAYLOAD_INVALID, "reason=" + reason + ", detail=" + detail);
        this.reason = reason;
    }
}
