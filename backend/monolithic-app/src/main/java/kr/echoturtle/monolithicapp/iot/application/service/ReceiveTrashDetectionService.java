package kr.echoturtle.monolithicapp.iot.application.service;

import kr.echoturtle.monolithicapp.common.persistence.UuidV7Generator;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.TrashDetectionPayload;
import kr.echoturtle.monolithicapp.iot.adapter.out.persistence.mongo.IotEventRawDocument;
import kr.echoturtle.monolithicapp.iot.application.event.recorded.TrashDetectionRecordedEvent;
import kr.echoturtle.monolithicapp.iot.application.port.in.ReceiveTrashDetectionUseCase;
import kr.echoturtle.monolithicapp.iot.application.port.out.CurrentRaidLookupPort;
import kr.echoturtle.monolithicapp.iot.application.port.out.IotEventRawRepository;
import kr.echoturtle.monolithicapp.iot.application.port.out.TrashDetectionRepository;
import kr.echoturtle.monolithicapp.iot.domain.TrashDetection;
import kr.echoturtle.monolithicapp.iot.domain.vo.DetectionStatus;
import kr.echoturtle.monolithicapp.iot.domain.vo.Position3D;
import kr.echoturtle.monolithicapp.iot.domain.vo.Size3D;
import kr.echoturtle.monolithicapp.iot.domain.vo.TrashClass;
import kr.echoturtle.monolithicapp.iot.observability.IotMetrics;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.UUID;

/**
 * 쓰레기 검출 이벤트 수신 애플리케이션 서비스.
 *
 * <p>MQTT subscriber thread 에서 {@link IotMqttDispatcher} 를 통해 동기 호출된다 ({@code @Async} 제거).
 * MongoDB 이벤트 원본 저장 → PostgreSQL 도메인 상태 저장 → recorded 이벤트 발행 순으로 처리한다.</p>
 * <p>MongoDB 쓰기 실패는 best-effort 로 로그만 남기고 도메인 처리를 차단하지 않는다.</p>
 * <p>{@code trash_id} UNIQUE constraint 로 at-least-once 중복 수신을 dedup 처리한다.
 * dedup 시에는 {@code TrashDetectionRecordedEvent} 를 발행하지 않는다.</p>
 * <p>{@link TrashDetectionRecordedEvent} 는 PG commit 이후 {@code afterCommit()} 에서 발행하여
 * rollback 시 downstream 이벤트가 전파되지 않음을 보장한다.</p>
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
    private final IotMetrics iotMetrics;
    private final ApplicationEventPublisher eventPublisher;
    private final UuidV7Generator uuidV7Generator;
    private final CurrentRaidLookupPort currentRaidLookupPort;

    /**
     * 쓰레기 검출 payload 를 동기 처리하여 이벤트 원본과 도메인 상태를 저장하고 commit 후 recorded 이벤트를 발행한다.
     *
     * <p>dedup 발생 시 ({@code trash_id} 중복) recorded 이벤트를 발행하지 않고 메트릭만 증가한다.</p>
     * <p>PG 트랜잭션 rollback 시 {@link TrashDetectionRecordedEvent} 는 발행되지 않는다.</p>
     * <p>raid 컨텍스트 lookup ({@link CurrentRaidLookupPort#findCurrentRaidIdByDeviceId(String)}) 은 본 쓰기 트랜잭션 안에서 수행된다.
     * 동일 트랜잭션의 read-after-write consistency 와 connection pool 단일 점유를 우선하여 REQUIRES_NEW 분리는 도입하지 않는다.
     * raid lifecycle 전이와 detection 도착의 race window 는 sub-second 라 raid 단위 집계의 경계 누락은 contract 상 허용된다.</p>
     *
     * @param deviceId topic 에서 추출한 디바이스 식별자
     * @param payload  역직렬화 및 검증 완료된 IoT JSON payload
     * @since 2026-05
     */
    @Override
    @Transactional
    public void handle(final String deviceId, final TrashDetectionPayload payload) {
        log.info("iot.sensor.handle deviceId={} trashId={} thread={}",
                deviceId, payload.trashId(), Thread.currentThread().getName());
        // 이벤트 원본 MongoDB 저장 (best-effort)
        saveRawEvent(deviceId, payload);

        // 도메인 상태 PostgreSQL 저장
        final UUID detectionId = this.uuidV7Generator.next();
        final TrashDetection domain = buildDomain(detectionId, deviceId, payload);

        try {
            this.trashDetectionRepository.save(domain);
        } catch (DataIntegrityViolationException dup) {
            // at-least-once 중복 수신 — trash_id UNIQUE constraint 위반 시 dedup
            log.info("쓰레기 검출 중복 수신 dedup: trashId={}, deviceId={}", payload.trashId(), deviceId);
            this.iotMetrics.incDedup("sensor");
            return;
        }

        // PG commit 후 recorded 이벤트 발행 — rollback 시 미발화 보장
        final TrashDetectionRecordedEvent recordedEvent =
                new TrashDetectionRecordedEvent(detectionId, payload.trashId(), deviceId, payload.observedAt());
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                eventPublisher.publishEvent(recordedEvent);
            }
        });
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
                    deviceId, payload.trashId(), e.getMessage(), e);
        }
    }

    private TrashDetection buildDomain(final UUID id, final String deviceId, final TrashDetectionPayload payload) {
        final TrashDetectionPayload.PositionPayload pos = payload.position();
        final TrashDetectionPayload.SizePayload sizePayload = payload.size();
        final TrashClass trashClass = TrashClass.fromClassId(payload.classId());

        final Size3D size = (sizePayload != null)
                ? new Size3D(sizePayload.dx(), sizePayload.dy(), sizePayload.dz())
                : null;

        final UUID raidId = this.currentRaidLookupPort.findCurrentRaidIdByDeviceId(deviceId)
                .orElse(null);

        return new TrashDetection(
                id,
                payload.trashId(),
                deviceId,
                trashClass.classId(),
                trashClass.wireName(),
                new Position3D(pos.frameId(), pos.x(), pos.y(), pos.z()),
                size,
                payload.confidence(),
                DetectionStatus.from(payload.status()),
                payload.assignedRobot(),
                payload.observedAt(),
                raidId,
                payload.imageUrl()
        );
    }
}
