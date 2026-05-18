package kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dispatcher;

import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.adapter.TrashDetectedEnvelopeAdapter;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.decoder.MqttPayloadDecoder;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.MqttEnvelope;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.handler.TrashDetectionMessageHandler;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.parser.ParsedIotTopic;
import kr.echoturtle.monolithicapp.iot.application.port.in.RecordIotEnvelopeUseCase;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 디코딩된 envelope 을 (1) raw 적재 use case 와 (2) envelope.type 에 따른 도메인 핸들러로 분기한다.
 *
 * <p>적재 순서가 중요하다 — raw 적재({@link RecordIotEnvelopeUseCase}) 를 먼저 수행하여
 * 도메인 라우팅에서 예외가 발생하거나 미지원 type 이라 skip 되더라도 envelope 원본은 손실되지 않는다.</p>
 *
 * <p>현재 도메인 라우팅: {@code trash_detected} 만 활성화.
 * 나머지 type(heartbeat, robot_status, command_result, error_report, bin_*, person_detected,
 * trash_status_update) 은 raw 적재만 한다.
 * 도메인 서비스가 이미 존재하는 type 도 dispatcher 분기를 추가하지 않은 한 활성화되지 않는다 (의도된 점진 enable).</p>
 *
 * @since 2026-05
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class IotMqttDispatcher {

    private static final String TYPE_TRASH_DETECTED = "trash_detected";

    private final MqttPayloadDecoder decoder;
    private final RecordIotEnvelopeUseCase recordEnvelope;
    private final TrashDetectedEnvelopeAdapter trashDetectedAdapter;
    private final TrashDetectionMessageHandler trashDetectionMessageHandler;

    /**
     * raw envelope 바이트를 디코딩하고 raw 적재 → 도메인 라우팅 순으로 처리한다.
     *
     * @param topic        파싱 완료된 토픽 정보 (deviceType, deviceId, channel 포함)
     * @param payloadBytes raw MQTT payload 바이트
     * @since 2026-05
     */
    public void dispatch(final ParsedIotTopic topic, final byte[] payloadBytes) {
        final MqttEnvelope envelope = this.decoder.decode(payloadBytes, MqttEnvelope.class);

        log.info("iot.mqtt.in deviceType={} deviceId={} channel={} type={} messageId={}",
                topic.deviceType(), topic.deviceId(), topic.channel(),
                envelope.type(), envelope.messageId());

        // (1) raw 적재 먼저 — 도메인 라우팅 실패해도 원본 손실 X
        this.recordEnvelope.record(topic, envelope);

        // (2) envelope.type 별 도메인 라우팅
        this.routeToDomain(topic, envelope);
    }

    private void routeToDomain(final ParsedIotTopic topic, final MqttEnvelope envelope) {
        final String type = envelope.type();
        if (TYPE_TRASH_DETECTED.equals(type)) {
            this.trashDetectedAdapter.tryConvert(envelope)
                    .ifPresent(payload -> this.trashDetectionMessageHandler.handle(topic, payload));
        }
        // 그 외 type 은 raw 적재로만 보존 (도메인 핸들러 미연결)
    }
}
