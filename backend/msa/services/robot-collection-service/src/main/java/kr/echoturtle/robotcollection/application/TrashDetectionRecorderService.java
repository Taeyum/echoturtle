package kr.echoturtle.robotcollection.application;

import kr.echoturtle.robotcollection.application.event.TrashDetectionDetectedEvent;
import kr.echoturtle.robotcollection.infrastructure.kafka.TrashDetectionRecordedPublisher;
import kr.echoturtle.robotcollection.infrastructure.persistence.TrashDetectionEntity;
import kr.echoturtle.robotcollection.infrastructure.persistence.TrashDetectionRepository;
import kr.echoturtle.robotcollection.infrastructure.persistence.enums.DetectionStatus;
import kr.echoturtle.robotcollection.infrastructure.robotdevice.RobotDeviceCurrentRaidClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * 쓰레기 감지 이벤트 기록 애플리케이션 서비스 — TrashDetection PG INSERT + afterCommit recorded 발행을 조율한다.
 *
 * <p><b>멱등 삽입</b>: {@code (device_id, trash_id)} UNIQUE 제약이 중복 INSERT 를 방지한다.
 * DB 레벨 보호 외에 사전 dedup 조회({@link TrashDetectionRepository#findByDeviceIdAndTrashId})를
 * 선행하여 불필요한 UNIQUE 위반 예외 발생을 줄인다.
 * UNIQUE 위반이 발생하면 {@code DataIntegrityViolationException} 을 catch 하고
 * afterCommit 발행을 skip 한다.</p>
 *
 * <p><b>raidId 보강 전략</b>: {@link RobotDeviceCurrentRaidClient} 로 현재 레이드 ID 를 조회한다.
 * 조회 실패(fail-closed) 시 raidId=null 로 PG INSERT 는 수행하지만 recorded 발행은 skip 한다.</p>
 *
 * <p><b>recorded 발행 skip 정책</b>:
 * <ul>
 *   <li>UNIQUE 충돌 INSERT skip ({@code persisted == null})</li>
 *   <li>raidId null (fail-closed)</li>
 *   <li>detectionStatus = LOST</li>
 * </ul>
 * 세 조건 중 하나라도 해당하면 afterCommit 에서 발행을 skip 한다.</p>
 *
 * <p><b>트랜잭션</b>: 클래스 레벨 {@code @Transactional(readOnly = true)}.
 * 쓰기 메서드 {@link #record(TrashDetectionDetectedEvent)} 는 메서드 레벨 {@code @Transactional} 로 오버라이드한다.
 * afterCommit publish 는 {@link TransactionSynchronizationManager} 로 트랜잭션 커밋 이후에 수행한다.</p>
 *
 * @since 2026-05-17
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TrashDetectionRecorderService {

    private final TrashDetectionRepository trashDetectionRepository;
    private final RobotDeviceCurrentRaidClient robotDeviceCurrentRaidClient;
    private final TrashDetectionRecordedPublisher recordedPublisher;

    /**
     * 쓰레기 감지 이벤트를 PG 에 기록하고 afterCommit 에서 recorded 이벤트를 발행한다.
     *
     * <p>사전 dedup 조회 → raidId 보강 → INSERT → afterCommit publish 순으로 진행된다.
     * UNIQUE 충돌 / raidId null / detectionStatus=LOST 에 해당하면 recorded 발행을 skip 한다.</p>
     *
     * <p>{@code deviceId} 는 Kafka partition key 에서 추출한 robotCode 형태이며 envelope.data
     * 에 들어있지 않아 별도 인자로 받는다. record 의 {@code event.deviceId()} 는 항상 null 이라
     * 무시하고 이 인자를 SoT 로 사용한다.</p>
     *
     * @param event    Kafka consumer 에서 역직렬화한 감지 이벤트 (not null)
     * @param deviceId Kafka partition key 의 robotCode (예: {@code TURTLE-001})
     * @since 2026-05-17
     */
    @Transactional
    public void record(final TrashDetectionDetectedEvent event) {
        // record 의 event.deviceId() 를 SoT 로 사용하는 backward-compat overload.
        // production 흐름에선 consumer 가 record(event, partitionKey) 를 호출하여 partition key 의 deviceId 를 명시 전달한다.
        this.record(event, event.deviceId());
    }

    /**
     * deviceId 를 별도 인자로 받는 record overload.
     *
     * @see #record(TrashDetectionDetectedEvent)
     */
    @Transactional
    public void record(final TrashDetectionDetectedEvent event, final String deviceId) {
        // ─── 1. 사전 dedup (UNIQUE 보호용 선행 조회) ──────────────────────────────
        final boolean alreadyExists = this.trashDetectionRepository
                .findByDeviceIdAndTrashId(deviceId, event.trashId())
                .isPresent();
        if (alreadyExists) {
            log.debug("TrashDetection 사전 dedup skip — deviceId={}, trashId={}",
                    deviceId, event.trashId());
            return;
        }

        // ─── 2. raidId 보강 (fail-closed) ─────────────────────────────────────────
        final UUID resolvedRaidId = this.robotDeviceCurrentRaidClient
                .findCurrentRaidId(deviceId)
                .orElse(null);

        // ─── 3. DetectionStatus 파싱 ──────────────────────────────────────────────
        final DetectionStatus detectionStatus;
        try {
            detectionStatus = DetectionStatus.valueOf(event.detectionStatus());
        } catch (final IllegalArgumentException | NullPointerException e) {
            log.warn("TrashDetection 알 수 없는 detectionStatus skip — deviceId={}, status={}",
                    deviceId, event.detectionStatus());
            return;
        }

        // ─── 4. Entity 생성 및 INSERT ─────────────────────────────────────────────
        final TrashDetectionEntity entityToSave = TrashDetectionEntity.create(
                event.trashId(),
                deviceId,
                resolvedRaidId,
                event.classId(),
                event.className(),
                detectionStatus,
                event.confidence(),
                toEntityPosition(event.position()),
                event.positionFrameId(),
                toEntitySize(event.size()),
                event.imageUrl(),
                event.observedAt(),
                OffsetDateTime.now()
        );

        TrashDetectionEntity persisted;
        try {
            persisted = this.trashDetectionRepository.saveAndFlush(entityToSave);
            log.debug("TrashDetection INSERT 완료 — detectionId={}, deviceId={}, trashId={}, raidId={}",
                    persisted.getId(), deviceId, event.trashId(), resolvedRaidId);
        } catch (final DataIntegrityViolationException e) {
            // at-least-once 환경에서 race condition 으로 UNIQUE 위반 발생 시 skip
            log.info("TrashDetection UNIQUE 충돌 skip (race condition) — deviceId={}, trashId={}",
                    deviceId, event.trashId());
            persisted = null;
        }

        // ─── 5. afterCommit 에서 recorded 발행 ───────────────────────────────────
        final TrashDetectionEntity finalPersisted = persisted;
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                recordedPublisher.publish(finalPersisted);
            }
        });
    }

    private static TrashDetectionEntity.Position toEntityPosition(
            final TrashDetectionDetectedEvent.Position pos) {
        if (pos == null) {
            return new TrashDetectionEntity.Position(0.0, 0.0, 0.0);
        }
        return new TrashDetectionEntity.Position(pos.x(), pos.y(), pos.z());
    }

    private static TrashDetectionEntity.Size toEntitySize(
            final TrashDetectionDetectedEvent.Size size) {
        if (size == null) {
            return null;
        }
        return new TrashDetectionEntity.Size(size.dx(), size.dy(), size.dz());
    }
}
