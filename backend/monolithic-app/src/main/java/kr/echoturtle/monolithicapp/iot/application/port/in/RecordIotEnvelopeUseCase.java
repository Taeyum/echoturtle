package kr.echoturtle.monolithicapp.iot.application.port.in;

import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.MqttEnvelope;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.parser.ParsedIotTopic;

/**
 * MQTT envelope 을 {@code iot_event_raw} 컬렉션에 그대로 적재하는 인바운드 포트.
 *
 * <p>Phase 12 Jetson MQTT 파일럿 단계의 단일 진입점. 도메인 핸들러(trash 상태머신 등)는
 * 아직 연결하지 않는다. envelope 의 type 별 분기를 도입하는 후속 단계에서도 이 포트는
 * raw audit 경로로 유지된다.</p>
 *
 * @since 2026-05
 */
public interface RecordIotEnvelopeUseCase {

    /**
     * 토픽 정보와 envelope 을 받아 raw 컬렉션에 적재한다.
     *
     * @param topic    파싱된 MQTT 토픽 (deviceType + deviceId + channel)
     * @param envelope 디코딩된 envelope ({@code message_id, type, timestamp, data})
     * @since 2026-05
     */
    void record(ParsedIotTopic topic, MqttEnvelope envelope);
}
