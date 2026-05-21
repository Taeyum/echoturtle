package kr.echoturtle.monolithicapp.iot.application.service;

import kr.echoturtle.monolithicapp.common.persistence.UuidV7Generator;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.RobotPosePayload;
import kr.echoturtle.monolithicapp.iot.adapter.out.persistence.mongo.IotEventRawDocument;
import kr.echoturtle.monolithicapp.iot.application.event.recorded.RobotPositionRecordedEvent;
import kr.echoturtle.monolithicapp.iot.application.port.out.IotEventRawRepository;
import kr.echoturtle.monolithicapp.iot.application.port.out.RobotPositionRepository;
import kr.echoturtle.monolithicapp.iot.domain.RobotPosition;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 로봇 위치 UPSERT 트랜잭션 실행기 — {@code @Transactional} 전용 Bean.
 *
 * <p>{@link ReceiveRobotPoseService} 의 {@code @Async} Bean 과 분리하여
 * 자기-호출(self-invocation) 문제 없이 트랜잭션 프록시가 정상 적용된다.</p>
 * <p>PG commit 이후 {@link TransactionSynchronization#afterCommit()} 을 통해
 * {@link RobotPositionRecordedEvent} 를 발행하여 rollback 시 이벤트가 발행되지 않음을 보장한다.</p>
 *
 * @since 2026-05
 */
@Slf4j
@Component
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class RobotPoseUpsertExecutor {

    private final RobotPositionRepository robotPositionRepository;
    private final IotEventRawRepository iotEventRawRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final UuidV7Generator uuidV7Generator;

    /**
     * 로봇 위치를 MongoDB 와 PostgreSQL 에 저장하고 commit 후 recorded 이벤트를 발행한다.
     *
     * <p>MongoDB 쓰기 실패는 best-effort 로 처리하며 PG UPSERT 를 차단하지 않는다.
     * PG 트랜잭션 rollback 시 {@link RobotPositionRecordedEvent} 는 발행되지 않는다.</p>
     *
     * @param deviceId IoT 디바이스 식별자
     * @param payload  역직렬화 및 검증 완료된 pose payload
     * @since 2026-05
     */
    @Transactional
    public void upsert(final String deviceId, final RobotPosePayload payload) {
        // 이벤트 원본 MongoDB 저장 (best-effort)
        try {
            this.iotEventRawRepository.save(
                    IotEventRawDocument.ofPose(this.uuidV7Generator.next(), deviceId, payload));
        } catch (Exception e) {
            log.warn("IoT pose 이벤트 원본 MongoDB 저장 실패: deviceId={}, error={}",
                    deviceId, e.getMessage(), e);
        }

        // 도메인 상태 UPSERT
        final RobotPosition domain = new RobotPosition(
                this.uuidV7Generator.next(),
                deviceId,
                payload.frameId(),
                payload.x(),
                payload.y(),
                payload.z(),
                payload.yaw(),
                payload.observedAt()
        );
        this.robotPositionRepository.upsert(domain);

        // PG commit 후 recorded 이벤트 발행 — rollback 시 미발화 보장
        final RobotPositionRecordedEvent recordedEvent =
                new RobotPositionRecordedEvent(deviceId, payload.observedAt());
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                eventPublisher.publishEvent(recordedEvent);
            }
        });
    }
}
