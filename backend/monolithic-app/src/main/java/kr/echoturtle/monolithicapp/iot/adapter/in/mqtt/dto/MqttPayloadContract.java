package kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto;

/**
 * Bean Validation 만으로 표현하기 어려운 MQTT payload 계약 위반 메시지를 산출한다.
 *
 * @since 2026-05
 */
public interface MqttPayloadContract {

    /**
     * payload 타입별 추가 계약 위반 메시지를 반환한다.
     *
     * @return 유효하면 null, 위반이면 메시지
     * @since 2026-05
     */
    String contractViolationMessage();
}
