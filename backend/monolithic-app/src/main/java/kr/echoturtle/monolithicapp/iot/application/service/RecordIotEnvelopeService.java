package kr.echoturtle.monolithicapp.iot.application.service;

import kr.echoturtle.monolithicapp.common.persistence.UuidV7Generator;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.MqttEnvelope;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.parser.ParsedIotTopic;
import kr.echoturtle.monolithicapp.iot.adapter.out.persistence.mongo.IotEventRawDocument;
import kr.echoturtle.monolithicapp.iot.application.port.in.RecordIotEnvelopeUseCase;
import kr.echoturtle.monolithicapp.iot.application.port.out.IotEventRawRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * {@link RecordIotEnvelopeUseCase} 의 application-layer 구현.
 *
 * <p>{@link IotEventRawDocument#ofEnvelope} 정적 팩토리로 도큐먼트를 만들고
 * {@link IotEventRawRepository} 포트로 저장한다. 인바운드 어댑터(dispatcher)는 이 포트를
 * 통해서만 raw 적재 경로에 접근하며, adapter.out 패키지를 직접 import 하지 않는다 (hexagonal 경계).</p>
 *
 * @since 2026-05
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RecordIotEnvelopeService implements RecordIotEnvelopeUseCase {

    private final IotEventRawRepository iotEventRawRepository;
    private final UuidV7Generator uuidV7Generator;

    @Override
    public void record(final ParsedIotTopic topic, final MqttEnvelope envelope) {
        final IotEventRawDocument doc = IotEventRawDocument.ofEnvelope(
                this.uuidV7Generator.next(), topic, envelope);
        this.iotEventRawRepository.save(doc);
    }
}
