package kr.echoturtle.monolithicapp.iot.application.service;

import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.RobotStatusPayload;
import kr.echoturtle.monolithicapp.iot.adapter.out.persistence.mongo.IotEventRawDocument;
import kr.echoturtle.monolithicapp.iot.application.event.RobotStatusReceivedEvent;
import kr.echoturtle.monolithicapp.iot.application.port.in.ReceiveRobotStatusUseCase;
import kr.echoturtle.monolithicapp.iot.application.port.out.IotEventRawRepository;
import kr.echoturtle.monolithicapp.iot.application.port.out.RobotStatusRepository;
import kr.echoturtle.monolithicapp.iot.domain.RobotStatus;
import kr.echoturtle.monolithicapp.iot.domain.vo.RobotState;
import kr.echoturtle.monolithicapp.common.persistence.UuidV7Generator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 로봇 상태 이벤트 수신 애플리케이션 서비스.
 *
 * <p>status 토픽은 retained + LWT.
 * DISCONNECTED 상태는 broker 가 keepalive 만료 시 자동 발행한다.</p>
 * <p>device_id 기준 UPSERT 로 PostgreSQL 최신 1행을 유지한다.</p>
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
    private final UuidV7Generator uuidV7Generator;

    /**
     * 로봇 상태 이벤트를 처리하여 최신 로봇 운영 상태를 갱신한다.
     *
     * @param event 수신된 로봇 상태 Spring 이벤트
     * @since 2026-05
     */
    @Override
    @Async("iotWorkerExecutor")
    @EventListener
    @Transactional
    public void handle(final RobotStatusReceivedEvent event) {
        final RobotStatusPayload payload = event.payload();
        final String deviceId = event.deviceId();

        // 이벤트 원본 MongoDB 저장 (best-effort)
        try {
            this.iotEventRawRepository.save(
                    IotEventRawDocument.ofStatus(this.uuidV7Generator.next(), deviceId, payload));
        } catch (Exception e) {
            log.warn("IoT status 이벤트 원본 MongoDB 저장 실패: deviceId={}, error={}", deviceId, e.getMessage());
        }

        // 도메인 상태 UPSERT
        final RobotState state = RobotState.from(payload.state());
        final RobotStatus domain = new RobotStatus(
                this.uuidV7Generator.next(),
                deviceId,
                state,
                payload.batteryPct(),
                payload.observedAt()
        );
        this.robotStatusRepository.upsert(domain);

        if (state == RobotState.DISCONNECTED) {
            log.warn("로봇 비정상 단절 감지 (LWT): deviceId={}, observedAt={}", deviceId, payload.observedAt());
        }
    }
}
