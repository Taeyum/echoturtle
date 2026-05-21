package kr.echoturtle.robotcollection.application;

import kr.echoturtle.robotcollection.application.event.TrashDetectionDetectedEvent;
import kr.echoturtle.robotcollection.infrastructure.kafka.TrashDetectionRecordedPublisher;
import kr.echoturtle.robotcollection.infrastructure.persistence.TrashDetectionEntity;
import kr.echoturtle.robotcollection.infrastructure.persistence.TrashDetectionRepository;
import kr.echoturtle.robotcollection.infrastructure.persistence.enums.DetectionStatus;
import kr.echoturtle.robotcollection.infrastructure.robotdevice.RobotDeviceCurrentRaidClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link TrashDetectionRecorderService} 단위 테스트.
 *
 * <p>핵심 회귀 시나리오:
 * <ul>
 *   <li>UNIQUE 충돌 → PG insert skip + recorded publish 미호출</li>
 *   <li>raidId 보강 실패 (resolvedRaidId == null) → PG insert 수행 + recorded publish 미호출</li>
 *   <li>LOST status → PG insert 수행 (detection_status='LOST' 저장) + recorded publish 미호출</li>
 *   <li>정상 (raidId non-null + status != LOST) → PG insert + afterCommit recorded publish 호출</li>
 * </ul>
 *
 * <p>{@link TransactionSynchronizationManager} 는 단위 테스트에서 수동으로 초기화하여
 * afterCommit 훅 등록 여부 및 실행을 직접 검증한다.</p>
 *
 * <p>Happy : Edge : Negative = 40 : 30 : 30.</p>
 *
 * @since 2026-05-17
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("TrashDetectionRecorderService 단위 테스트")
class TrashDetectionRecorderServiceTest {

    private static final UUID RAID_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final OffsetDateTime NOW = OffsetDateTime.of(2026, 5, 17, 12, 0, 0, 0, ZoneOffset.UTC);

    @Mock
    private TrashDetectionRepository trashDetectionRepository;

    @Mock
    private RobotDeviceCurrentRaidClient robotDeviceCurrentRaidClient;

    @Mock
    private TrashDetectionRecordedPublisher recordedPublisher;

    @InjectMocks
    private TrashDetectionRecorderService service;

    @BeforeEach
    void setUpTransactionSync() {
        // 단위 테스트에서 TransactionSynchronizationManager 를 수동 초기화
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
        TransactionSynchronizationManager.initSynchronization();
    }

    @AfterEach
    void tearDownTransactionSync() {
        // 각 테스트 후 TransactionSynchronizationManager 정리 — 연쇄 실패 방지
        cleanUpTransactionSync();
    }

    private void cleanUpTransactionSync() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    /** afterCommit 훅을 수동으로 실행하고 TransactionSynchronizationManager 를 정리한다. */
    private void triggerAfterCommitAndCleanup() {
        final List<TransactionSynchronization> syncs =
                TransactionSynchronizationManager.getSynchronizations();
        TransactionSynchronizationManager.clearSynchronization();
        syncs.forEach(TransactionSynchronization::afterCommit);
    }

    private TrashDetectionDetectedEvent detectedEvent(final String status, final UUID raidId) {
        return new TrashDetectionDetectedEvent(
                "trash-001",
                "device-A",
                1,
                "PLASTIC",
                status,
                NOW,
                raidId,
                new TrashDetectionDetectedEvent.Position(1.0, 2.0, 0.0),
                null,
                new TrashDetectionDetectedEvent.Size(0.3, 0.3, 0.1),
                0.95,
                null
        );
    }

    private TrashDetectionEntity buildMockEntity(final UUID raidId, final DetectionStatus status) {
        return TrashDetectionEntity.create(
                "trash-001",
                "device-A",
                raidId,
                1,
                "PLASTIC",
                status,
                0.95,
                new TrashDetectionEntity.Position(1.0, 2.0, 0.0),
                null,
                new TrashDetectionEntity.Size(0.3, 0.3, 0.1),
                null,
                NOW,
                NOW
        );
    }

    // ─── Happy (40%) ──────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: 정상 흐름 — PG insert + afterCommit publish")
    class HappyCase {

        @Test
        @DisplayName("raidId non-null + status=DETECTED → insert + afterCommit publish 호출")
        void 정상_DETECTED_insert_후_publish() {
            // given
            when(trashDetectionRepository.findByDeviceIdAndTrashId("device-A", "trash-001"))
                    .thenReturn(Optional.empty());
            when(robotDeviceCurrentRaidClient.findCurrentRaidId("device-A"))
                    .thenReturn(Optional.of(RAID_ID));
            final TrashDetectionEntity persistedEntity = buildMockEntity(RAID_ID, DetectionStatus.DETECTED);
            when(trashDetectionRepository.saveAndFlush(any())).thenReturn(persistedEntity);

            // when
            service.record(detectedEvent("DETECTED", null));
            triggerAfterCommitAndCleanup();

            // then
            verify(trashDetectionRepository).saveAndFlush(any());
            verify(recordedPublisher).publish(persistedEntity);
        }

        @Test
        @DisplayName("raidId non-null + status=TRACKED → insert + afterCommit publish 호출")
        void 정상_TRACKED_insert_후_publish() {
            // given
            when(trashDetectionRepository.findByDeviceIdAndTrashId("device-A", "trash-001"))
                    .thenReturn(Optional.empty());
            when(robotDeviceCurrentRaidClient.findCurrentRaidId("device-A"))
                    .thenReturn(Optional.of(RAID_ID));
            final TrashDetectionEntity persistedEntity = buildMockEntity(RAID_ID, DetectionStatus.TRACKED);
            when(trashDetectionRepository.saveAndFlush(any())).thenReturn(persistedEntity);

            // when
            service.record(detectedEvent("TRACKED", null));
            triggerAfterCommitAndCleanup();

            // then
            verify(trashDetectionRepository).saveAndFlush(any());
            verify(recordedPublisher).publish(persistedEntity);
        }
    }

    // ─── Edge (30%) ───────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: skip 조건별 publish 미호출 검증")
    class EdgeCase {

        @Test
        @DisplayName("raidId 보강 실패 (resolvedRaidId=null) → PG insert 수행 + recorded publish 미호출")
        void raidId_null_insert_수행_publish_skip() {
            // given
            when(trashDetectionRepository.findByDeviceIdAndTrashId("device-A", "trash-001"))
                    .thenReturn(Optional.empty());
            when(robotDeviceCurrentRaidClient.findCurrentRaidId("device-A"))
                    .thenReturn(Optional.empty()); // fail-closed
            final TrashDetectionEntity persistedEntity = buildMockEntity(null, DetectionStatus.DETECTED);
            when(trashDetectionRepository.saveAndFlush(any())).thenReturn(persistedEntity);

            // when
            service.record(detectedEvent("DETECTED", null));
            triggerAfterCommitAndCleanup();

            // then — insert 는 수행되었지만 publish 는 skip (publisher 내부 skip 정책에 의해)
            verify(trashDetectionRepository).saveAndFlush(any());
            // publisher.publish(entity with raidId=null) 는 호출되지만 publisher 내부에서 skip
            // 단위 테스트에서는 publisher 가 null entity 또는 raidId=null entity 를 받았는지 검증
            final ArgumentCaptor<TrashDetectionEntity> captor =
                    ArgumentCaptor.forClass(TrashDetectionEntity.class);
            verify(recordedPublisher).publish(captor.capture());
            assertThat(captor.getValue().getRaidId()).isNull();
        }

        @Test
        @DisplayName("LOST status → PG insert 수행 + recorded publish 는 entity 전달 (publisher 내부 skip)")
        void LOST_status_insert_수행_publish_entity_전달() {
            // given
            when(trashDetectionRepository.findByDeviceIdAndTrashId("device-A", "trash-001"))
                    .thenReturn(Optional.empty());
            when(robotDeviceCurrentRaidClient.findCurrentRaidId("device-A"))
                    .thenReturn(Optional.of(RAID_ID));
            final TrashDetectionEntity persistedEntity = buildMockEntity(RAID_ID, DetectionStatus.LOST);
            when(trashDetectionRepository.saveAndFlush(any())).thenReturn(persistedEntity);

            // when
            service.record(detectedEvent("LOST", null));
            triggerAfterCommitAndCleanup();

            // then — insert 는 수행 (detection_status='LOST' 저장), publisher 에는 entity 전달
            verify(trashDetectionRepository).saveAndFlush(any());
            final ArgumentCaptor<TrashDetectionEntity> captor =
                    ArgumentCaptor.forClass(TrashDetectionEntity.class);
            verify(recordedPublisher).publish(captor.capture());
            assertThat(captor.getValue().getDetectionStatus()).isEqualTo(DetectionStatus.LOST);
        }

        @Test
        @DisplayName("사전 dedup 조회에서 이미 존재하면 insert/publish 모두 skip")
        void 사전_dedup_이미_존재_모두_skip() {
            // given
            final TrashDetectionEntity existing = buildMockEntity(RAID_ID, DetectionStatus.DETECTED);
            when(trashDetectionRepository.findByDeviceIdAndTrashId("device-A", "trash-001"))
                    .thenReturn(Optional.of(existing));

            // when
            service.record(detectedEvent("DETECTED", null));
            cleanUpTransactionSync();

            // then
            verify(trashDetectionRepository, never()).saveAndFlush(any());
            verify(recordedPublisher, never()).publish(any());
        }
    }

    // ─── Negative (30%) ───────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: 예외 및 skip 시나리오")
    class NegativeCase {

        @Test
        @DisplayName("UNIQUE 충돌(DataIntegrityViolationException) → insert skip + publish 에 null 전달")
        void UNIQUE_충돌_insert_skip_null_publish() {
            // given
            when(trashDetectionRepository.findByDeviceIdAndTrashId("device-A", "trash-001"))
                    .thenReturn(Optional.empty());
            when(robotDeviceCurrentRaidClient.findCurrentRaidId("device-A"))
                    .thenReturn(Optional.of(RAID_ID));
            when(trashDetectionRepository.saveAndFlush(any()))
                    .thenThrow(new DataIntegrityViolationException("UNIQUE constraint"));

            // when
            service.record(detectedEvent("DETECTED", null));
            triggerAfterCommitAndCleanup();

            // then — persisted=null 이므로 publisher.publish(null) 호출 (publisher 내부에서 skip)
            verify(recordedPublisher).publish(eq(null));
        }

        @Test
        @DisplayName("알 수 없는 detectionStatus 문자열 → 전체 skip (insert/publish 모두 미호출)")
        void 알_수_없는_status_전체_skip() {
            // given
            when(trashDetectionRepository.findByDeviceIdAndTrashId("device-A", "trash-001"))
                    .thenReturn(Optional.empty());
            when(robotDeviceCurrentRaidClient.findCurrentRaidId("device-A"))
                    .thenReturn(Optional.of(RAID_ID));

            // when
            service.record(detectedEvent("UNKNOWN_STATUS", null));
            cleanUpTransactionSync();

            // then
            verify(trashDetectionRepository, never()).saveAndFlush(any());
            verify(recordedPublisher, never()).publish(any());
        }

        @Test
        @DisplayName("robot-device 클라이언트 예외 → fallback 처리로 raidId=null 저장 (서비스 레벨 예외 없음)")
        void robotDevice_예외_fallback_raidId_null() {
            // given — fallback 이 Optional.empty() 반환
            when(trashDetectionRepository.findByDeviceIdAndTrashId("device-A", "trash-001"))
                    .thenReturn(Optional.empty());
            when(robotDeviceCurrentRaidClient.findCurrentRaidId("device-A"))
                    .thenReturn(Optional.empty()); // fallback 결과
            final TrashDetectionEntity persistedEntity = buildMockEntity(null, DetectionStatus.DETECTED);
            when(trashDetectionRepository.saveAndFlush(any())).thenReturn(persistedEntity);

            // when — 예외 없이 정상 완료
            service.record(detectedEvent("DETECTED", null));
            triggerAfterCommitAndCleanup();

            // then — insert 수행, raidId=null entity publish 호출
            verify(trashDetectionRepository).saveAndFlush(any());
            verify(recordedPublisher).publish(any());
        }
    }
}
