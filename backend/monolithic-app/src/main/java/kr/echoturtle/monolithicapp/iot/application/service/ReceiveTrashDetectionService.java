package kr.echoturtle.monolithicapp.iot.application.service;

import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.TrashDetectionPayload;
import kr.echoturtle.monolithicapp.iot.adapter.out.persistence.mongo.IotEventRawDocument;
import kr.echoturtle.monolithicapp.iot.application.event.TrashDetectedEvent;
import kr.echoturtle.monolithicapp.iot.application.port.in.ReceiveTrashDetectionUseCase;
import kr.echoturtle.monolithicapp.iot.application.port.out.IotEventRawRepository;
import kr.echoturtle.monolithicapp.iot.application.port.out.TrashDetectionRepository;
import kr.echoturtle.monolithicapp.iot.domain.TrashDetection;
import kr.echoturtle.monolithicapp.iot.domain.vo.DetectionStatus;
import kr.echoturtle.monolithicapp.iot.domain.vo.Position3D;
import kr.echoturtle.monolithicapp.iot.domain.vo.Size3D;
import kr.echoturtle.monolithicapp.common.persistence.UuidV7Generator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;

/**
 * 쓰레기 검출 이벤트 수신 애플리케이션 서비스.
 *
 * <p>{@code @Async("iotWorkerExecutor") @EventListener} 조합으로
 * MQTT subscriber thread 와 DB 쓰기 thread 를 분리한다.</p>
 * <p>MongoDB 이벤트 원본 저장 → PostgreSQL 도메인 상태 저장 순으로 처리한다.
 * MongoDB 쓰기 실패는 로그만 남기고 도메인 처리를 차단하지 않는다.</p>
 * <p>{@code trash_id} UNIQUE constraint 로 at-least-once 중복 수신을 dedup 처리한다.</p>
 *
 * @since 2026-05
 */
@Slf4j
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class ReceiveTrashDetectionService implements ReceiveTrashDetectionUseCase {

    private final TrashDetectionRepository trashDetectionRepository;
    private final IotEventRawRepository iotEventRawRepository;
    private final UuidV7Generator uuidV7Generator;

    /**
     * 쓰레기 검출 이벤트를 처리하여 이벤트 원본과 도메인 상태를 저장한다.
     *
     * @param event 수신된 쓰레기 검출 Spring 이벤트
     * @since 2026-05
     */
    @Override
    @Async("iotWorkerExecutor")
    @EventListener
    @Transactional
    public void handle(final TrashDetectedEvent event) {
        final TrashDetectionPayload payload = event.payload();
        final String deviceId = event.deviceId();

        // 이벤트 원본 MongoDB 저장 (best-effort)
        saveRawEvent(deviceId, payload);

        // 도메인 상태 PostgreSQL 저장
        saveDetectionDomain(deviceId, payload);
    }

    private void saveRawEvent(final String deviceId, final TrashDetectionPayload payload) {
        try {
            final IotEventRawDocument doc = IotEventRawDocument.ofSensor(
                    this.uuidV7Generator.next(),
                    deviceId,
                    payload
            );
            this.iotEventRawRepository.save(doc);
        } catch (Exception e) {
            log.warn("IoT 이벤트 원본 MongoDB 저장 실패 (best-effort) — deviceId={}, trashId={}, error={}",
                    deviceId, payload.trashId(), e.getMessage());
        }
    }

    private void saveDetectionDomain(final String deviceId, final TrashDetectionPayload payload) {
        final TrashDetectionPayload.PositionPayload pos = payload.position();
        final TrashDetectionPayload.SizePayload sizePayload = payload.size();

        final Size3D size = (sizePayload != null)
                ? new Size3D(sizePayload.dx(), sizePayload.dy(), sizePayload.dz())
                : null;

        final TrashDetection domain = new TrashDetection(
                this.uuidV7Generator.next(),
                payload.trashId(),
                deviceId,
                payload.classId(),
                payload.className(),
                new Position3D(pos.frameId(), pos.x(), pos.y(), pos.z()),
                size,
                payload.confidence(),
                DetectionStatus.from(payload.status()),
                payload.assignedRobot(),
                payload.observedAt()
        );

        try {
            this.trashDetectionRepository.save(domain);
        } catch (DataIntegrityViolationException dup) {
            // at-least-once 중복 수신 — trash_id UNIQUE constraint 위반 시 dedup
            log.info("쓰레기 검출 중복 수신 dedup: trashId={}, deviceId={}", payload.trashId(), deviceId);
        }
    }
}
