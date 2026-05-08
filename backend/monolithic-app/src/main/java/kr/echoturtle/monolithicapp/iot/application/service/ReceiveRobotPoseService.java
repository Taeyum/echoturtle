package kr.echoturtle.monolithicapp.iot.application.service;

import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.RobotPosePayload;
import kr.echoturtle.monolithicapp.iot.application.event.inbound.MqttRobotPoseReceivedEvent;
import kr.echoturtle.monolithicapp.iot.application.port.in.ReceiveRobotPoseUseCase;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

/**
 * 로봇 위치 이벤트 수신 애플리케이션 서비스.
 *
 * <p>pose 토픽은 QoS 0 — 손실 허용. 다음 frame 이 1초 후 갱신한다.</p>
 * <p>device_id 기준 UPSERT 로 PostgreSQL 최신 1행을 유지한다.</p>
 * <p>{@code @Async @EventListener} 로 {@link MqttRobotPoseReceivedEvent} 를 소비하여
 * MQTT subscriber thread 를 즉시 해제한다.</p>
 * <p>{@code @Transactional} 은 별도 Bean 인 {@link RobotPoseUpsertExecutor} 에서만 선언하여
 * 자기-호출(self-invocation) 문제를 회피하고 {@code @Async} 와 트랜잭션 프록시가 각각 정상 적용된다.</p>
 *
 * @since 2026-05
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReceiveRobotPoseService implements ReceiveRobotPoseUseCase {

    private final RobotPoseUpsertExecutor upsertExecutor;

    /**
     * 로봇 위치 inbound 이벤트를 비동기 처리하여 최신 위치 상태를 갱신하고 recorded 이벤트를 발행한다.
     *
     * <p>{@code @Async("iotWorkerExecutor")} 로 실행되어 MQTT subscriber thread 를 즉시 해제한다.
     * 실제 DB 접근과 이벤트 발행은 {@link RobotPoseUpsertExecutor#upsert} 에 위임하여
     * {@code @Transactional} 프록시가 별도 Bean 에서 정상 동작한다.</p>
     *
     * @param event 수신된 로봇 위치 inbound 이벤트
     * @since 2026-05
     */
    @Override
    @Async("iotWorkerExecutor")
    @EventListener
    public void handleAsync(final MqttRobotPoseReceivedEvent event) {
        final String deviceId = event.deviceId();
        final RobotPosePayload payload = event.payload();

        log.info("iot.pose.worker.in deviceId={} thread={}",
                deviceId, Thread.currentThread().getName());

        this.upsertExecutor.upsert(deviceId, payload);
    }
}
