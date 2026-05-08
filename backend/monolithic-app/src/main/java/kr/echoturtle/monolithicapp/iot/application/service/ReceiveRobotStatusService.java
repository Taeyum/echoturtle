package kr.echoturtle.monolithicapp.iot.application.service;

import kr.echoturtle.monolithicapp.common.persistence.UuidV7Generator;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.RobotStatusPayload;
import kr.echoturtle.monolithicapp.iot.adapter.out.persistence.mongo.IotEventRawDocument;
import kr.echoturtle.monolithicapp.iot.application.event.recorded.RobotStatusRecordedEvent;
import kr.echoturtle.monolithicapp.iot.application.port.in.ReceiveRobotStatusUseCase;
import kr.echoturtle.monolithicapp.iot.application.port.out.IotEventRawRepository;
import kr.echoturtle.monolithicapp.iot.application.port.out.RobotStatusRepository;
import kr.echoturtle.monolithicapp.iot.domain.RobotStatus;
import kr.echoturtle.monolithicapp.iot.domain.vo.RobotState;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.OffsetDateTime;

/**
 * 로봇 상태 이벤트 수신 애플리케이션 서비스.
 *
 * <p>status 토픽은 retained + LWT. DISCONNECTED 상태는 broker 가 keepalive 만료 시 자동 발행한다.</p>
 * <p>device_id 기준 UPSERT 로 PostgreSQL 최신 1행을 유지한다.</p>
 * <p>정상 status 는 {@code statusOrderedAt = observedAt},
 * DISCONNECTED/LWT 는 {@code statusOrderedAt = receivedAt} 으로 설정한다.</p>
 * <p>{@link RobotStatusRecordedEvent} 는 PG commit 이후 {@code afterCommit()} 에서 발행하여
 * rollback 시 downstream 이벤트가 전파되지 않음을 보장한다.</p>
 *
 * @since 2026-05
 */
@Slf4j
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class ReceiveRobotStatusService implements ReceiveRobotStatusUseCase {

    private final RobotStatusRepository robotStatusRepository;
    private final IotEventRawRepository iotEventRawRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final UuidV7Generator uuidV7Generator;

    /**
     * 로봇 상태 payload 를 동기 처리하여 최신 운영 상태를 갱신하고 commit 후 recorded 이벤트를 발행한다.
     *
     * <p>DISCONNECTED/LWT 수신 시 {@code statusOrderedAt = receivedAt} 으로 설정하여
     * broker 자동 발행 메시지의 stale guard 를 정확히 적용한다.</p>
     * <p>PG 트랜잭션 rollback 시 {@link RobotStatusRecordedEvent} 는 발행되지 않는다.</p>
     *
     * @param deviceId topic 에서 추출한 디바이스 식별자
     * @param payload  역직렬화 및 검증 완료된 IoT JSON payload
     * @since 2026-05
     */
    @Override
    @Transactional
    public void handle(final String deviceId, final RobotStatusPayload payload) {
        // 이벤트 원본 MongoDB 저장 (best-effort)
        try {
            this.iotEventRawRepository.save(
                    IotEventRawDocument.ofStatus(this.uuidV7Generator.next(), deviceId, payload));
        } catch (Exception e) {
            log.warn("IoT status 이벤트 원본 MongoDB 저장 실패: deviceId={}, error={}", deviceId, e.getMessage());
        }

        final RobotState state = RobotState.from(payload.state());
        final OffsetDateTime receivedAt = OffsetDateTime.now();

        // LWT/DISCONNECTED: statusOrderedAt = receivedAt (broker 자동 발행 시각 기준)
        // 정상 status: statusOrderedAt = observedAt (디바이스 실제 관측 시각 기준)
        final OffsetDateTime statusOrderedAt = (state == RobotState.DISCONNECTED)
                ? receivedAt
                : payload.observedAt();

        final RobotStatus domain = new RobotStatus(
                this.uuidV7Generator.next(),
                deviceId,
                state,
                payload.batteryPct(),
                payload.observedAt(),
                receivedAt,
                statusOrderedAt
        );
        this.robotStatusRepository.upsert(domain);

        if (state == RobotState.DISCONNECTED) {
            log.warn("로봇 비정상 단절 감지 (LWT): deviceId={}, receivedAt={}", deviceId, receivedAt);
        }

        // PG commit 후 recorded 이벤트 발행 — rollback 시 미발화 보장
        final RobotStatusRecordedEvent recordedEvent = new RobotStatusRecordedEvent(
                deviceId,
                state.name(),
                payload.batteryPct(),
                payload.observedAt(),
                receivedAt,
                statusOrderedAt
        );
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                eventPublisher.publishEvent(recordedEvent);
            }
        });
    }
}
