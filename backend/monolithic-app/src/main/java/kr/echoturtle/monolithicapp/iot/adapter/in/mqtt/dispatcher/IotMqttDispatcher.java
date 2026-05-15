package kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dispatcher;

import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.decoder.MqttPayloadDecoder;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.MqttEnvelope;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.parser.ParsedIotTopic;
import kr.echoturtle.monolithicapp.iot.application.port.in.RecordIotEnvelopeUseCase;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 디코딩된 envelope 을 {@link RecordIotEnvelopeUseCase} 포트로 위임한다.
 *
 * <p><b>파일럿 단계 (Phase 12)</b>: 도메인 로직(trash 상태머신, 플로깅 세션 업데이트, SSE 푸시)은
 * 아직 연결하지 않는다. 모든 envelope 은 토픽 channel + envelope.type 정보와 함께 raw 적재만 한다.</p>
 *
 * <p>후속 단계에서 envelope.type 별 dispatch 분기를 추가할 때 이 클래스에 switch 문을 도입하면 된다.
 * 기존 도메인 서비스({@code ReceiveTrashDetectionService} 등) 는 그대로 둔 채 호출 경로만 살리면 된다.</p>
 *
 * @since 2026-05
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class IotMqttDispatcher {

    private final MqttPayloadDecoder decoder;
    private final RecordIotEnvelopeUseCase recordEnvelope;

    /**
     * raw envelope 바이트를 디코딩한 뒤 raw 적재 use case 로 위임한다.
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

        this.recordEnvelope.record(topic, envelope);
    }
}
