package kr.echoturtle.monolithicapp.iot.application.service;

import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.CommandAckPayload;
import kr.echoturtle.monolithicapp.iot.adapter.out.persistence.mongo.IotEventRawDocument;
import kr.echoturtle.monolithicapp.iot.application.event.CommandAckedEvent;
import kr.echoturtle.monolithicapp.iot.application.port.in.ReceiveCommandAckUseCase;
import kr.echoturtle.monolithicapp.iot.application.port.out.IotEventRawRepository;
import kr.echoturtle.monolithicapp.common.persistence.UuidV7Generator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 명령 ACK 이벤트 수신 애플리케이션 서비스.
 *
 * <p>모놀리식 단계에서 명령 발신은 미구현이므로
 * ACK 수신은 MongoDB 이벤트 원본 저장 및 로깅 목적으로만 처리한다.</p>
 *
 * @since 2026-05
 */
@Slf4j
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class ReceiveCommandAckService implements ReceiveCommandAckUseCase {

    private final IotEventRawRepository iotEventRawRepository;
    private final UuidV7Generator uuidV7Generator;

    /**
     * 명령 확인 응답 이벤트를 처리하여 이벤트 원본을 저장하고 로그를 남긴다.
     *
     * @param event 수신된 명령 ACK Spring 이벤트
     * @since 2026-05
     */
    @Override
    @Async("iotWorkerExecutor")
    @EventListener
    @Transactional
    public void handle(final CommandAckedEvent event) {
        final CommandAckPayload payload = event.payload();
        final String deviceId = event.deviceId();

        // 이벤트 원본 MongoDB 저장 (best-effort)
        try {
            this.iotEventRawRepository.save(
                    IotEventRawDocument.ofAck(this.uuidV7Generator.next(), deviceId, payload));
        } catch (Exception e) {
            log.warn("IoT ack 이벤트 원본 MongoDB 저장 실패: deviceId={}, commandId={}, error={}",
                    deviceId, payload.commandId(), e.getMessage());
        }

        // 모놀리식 단계 — 로그만 기록 (명령 발신 미구현)
        log.info("CommandAck 수신 (파이프라인 검증): deviceId={}, commandId={}, result={}",
                deviceId, payload.commandId(), payload.result());
    }
}
