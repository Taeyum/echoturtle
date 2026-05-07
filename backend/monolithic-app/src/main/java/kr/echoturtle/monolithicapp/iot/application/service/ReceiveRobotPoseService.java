package kr.echoturtle.monolithicapp.iot.application.service;

import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.RobotPosePayload;
import kr.echoturtle.monolithicapp.iot.adapter.out.persistence.mongo.IotEventRawDocument;
import kr.echoturtle.monolithicapp.iot.application.event.inbound.MqttRobotPoseReceivedEvent;
import kr.echoturtle.monolithicapp.iot.application.event.recorded.RobotPositionRecordedEvent;
import kr.echoturtle.monolithicapp.iot.application.port.in.ReceiveRobotPoseUseCase;
import kr.echoturtle.monolithicapp.iot.application.port.out.IotEventRawRepository;
import kr.echoturtle.monolithicapp.iot.application.port.out.RobotPositionRepository;
import kr.echoturtle.monolithicapp.iot.domain.RobotPosition;
import kr.echoturtle.monolithicapp.common.persistence.UuidV7Generator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 로봇 위치 이벤트 수신 애플리케이션 서비스.
 *
 * <p>pose 토픽은 QoS 0 — 손실 허용. 다음 frame 이 1초 후 갱신한다.</p>
 * <p>device_id 기준 UPSERT 로 PostgreSQL 최신 1행을 유지한다.</p>
 * <p>{@code @Async @EventListener} 로 {@link MqttRobotPoseReceivedEvent} 를 소비하여
 * MQTT subscriber thread 를 즉시 해제한다.</p>
 *
 * @since 2026-05
 */
@Slf4j
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class ReceiveRobotPoseService implements ReceiveRobotPoseUseCase {

    private final RobotPositionRepository robotPositionRepository;
    private final IotEventRawRepository iotEventRawRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final UuidV7Generator uuidV7Generator;

    /**
     * 로봇 위치 inbound 이벤트를 비동기 처리하여 최신 위치 상태를 갱신하고 recorded 이벤트를 발행한다.
     *
     * <p>{@code @Async("iotWorkerExecutor")} 로 실행되어 MQTT subscriber thread 를 즉시 해제한다.
     * pose 는 QoS 0 이므로 일부 손실은 허용하며, 다음 frame 이 자연 갱신한다.</p>
     *
     * @param event 수신된 로봇 위치 inbound 이벤트
     * @since 2026-05
     */
    @Override
    @Async("iotWorkerExecutor")
    @EventListener
    @Transactional
    public void handleAsync(final MqttRobotPoseReceivedEvent event) {
        final RobotPosePayload payload = event.payload();
        final String deviceId = event.deviceId();

        log.info("iot.pose.worker.in deviceId={} thread={}",
                deviceId, Thread.currentThread().getName());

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

        // upsert 직후 recorded 이벤트 발행 (downstream consumer 용)
        this.eventPublisher.publishEvent(
                new RobotPositionRecordedEvent(deviceId, payload.observedAt()));
    }
}
