package kr.echoturtle.monolithicapp.iot.application.service;

import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.CommandAckPayload;
import kr.echoturtle.monolithicapp.iot.adapter.out.persistence.mongo.IotEventRawDocument;
import kr.echoturtle.monolithicapp.iot.application.event.recorded.RobotCommandAckRecordedEvent;
import kr.echoturtle.monolithicapp.iot.application.port.in.ReceiveCommandAckUseCase;
import kr.echoturtle.monolithicapp.iot.application.port.out.IotEventRawRepository;
import kr.echoturtle.monolithicapp.iot.application.port.out.RobotCommandAckRepository;
import kr.echoturtle.monolithicapp.iot.domain.CommandAck;
import kr.echoturtle.monolithicapp.common.persistence.UuidV7Generator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * 명령 ACK 이벤트 수신 애플리케이션 서비스.
 *
 * <p>MQTT subscriber thread 에서 {@link IotMqttDispatcher} 를 통해 동기 호출된다 ({@code @Async} 제거).
 * MongoDB 이벤트 원본 저장 → PostgreSQL ACK 영속화 → recorded 이벤트 발행 순으로 처리한다.</p>
 * <p>{@code command_id} UNIQUE constraint 로 at-least-once 중복 수신을 dedup 처리한다.
 * dedup 시에는 {@code RobotCommandAckRecordedEvent} 를 발행하지 않는다.</p>
 *
 * @since 2026-05
 */
@Slf4j
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class ReceiveCommandAckService implements ReceiveCommandAckUseCase {

    private final RobotCommandAckRepository robotCommandAckRepository;
    private final IotEventRawRepository iotEventRawRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final UuidV7Generator uuidV7Generator;

    /**
     * 명령 확인 응답 payload 를 동기 처리하여 PG 에 저장하고 recorded 이벤트를 발행한다.
     *
     * <p>dedup 발생 시 ({@code command_id} 중복) recorded 이벤트를 발행하지 않는다.</p>
     *
     * @param deviceId topic 에서 추출한 디바이스 식별자
     * @param payload  역직렬화 및 검증 완료된 IoT JSON payload
     * @since 2026-05
     */
    @Override
    @Transactional
    public void handle(final String deviceId, final CommandAckPayload payload) {
        // 이벤트 원본 MongoDB 저장 (best-effort)
        try {
            this.iotEventRawRepository.save(
                    IotEventRawDocument.ofAck(this.uuidV7Generator.next(), deviceId, payload));
        } catch (Exception e) {
            log.warn("IoT ack 이벤트 원본 MongoDB 저장 실패: deviceId={}, commandId={}, error={}",
                    deviceId, payload.commandId(), e.getMessage());
        }

        final UUID ackId = this.uuidV7Generator.next();
        final CommandAck commandAck = new CommandAck(
                payload.commandId(),
                deviceId,
                payload.result(),
                payload.reason(),
                payload.observedAt()
        );

        try {
            this.robotCommandAckRepository.save(commandAck);
        } catch (DataIntegrityViolationException dup) {
            // at-least-once 중복 수신 — command_id UNIQUE constraint 위반 시 dedup
            log.info("CommandAck 중복 수신 dedup: commandId={}, deviceId={}", payload.commandId(), deviceId);
            return;
        }

        log.info("CommandAck 수신 저장 완료: deviceId={}, commandId={}, result={}",
                deviceId, payload.commandId(), payload.result());

        // PG commit 후 recorded 이벤트 발행 (downstream consumer 용)
        this.eventPublisher.publishEvent(
                new RobotCommandAckRecordedEvent(
                        ackId,
                        UUID.fromString(payload.commandId()),
                        deviceId,
                        payload.result(),
                        payload.observedAt()
                ));
    }
}
