package kr.echoturtle.monolithicapp.iot.application.service;

import kr.echoturtle.monolithicapp.common.persistence.UuidV7Generator;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.TrashDetectionPayload;
import kr.echoturtle.monolithicapp.iot.application.event.recorded.TrashDetectionRecordedEvent;
import kr.echoturtle.monolithicapp.iot.application.port.out.CurrentRaidLookupPort;
import kr.echoturtle.monolithicapp.iot.application.port.out.IotEventRawRepository;
import kr.echoturtle.monolithicapp.iot.application.port.out.TrashDetectionRepository;
import kr.echoturtle.monolithicapp.iot.domain.TrashDetection;
import kr.echoturtle.monolithicapp.iot.observability.IotMetrics;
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
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * ReceiveTrashDetectionService 단위 테스트.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("ReceiveTrashDetectionService")
class ReceiveTrashDetectionServiceTest {

    @Mock
    private TrashDetectionRepository trashDetectionRepository;

    @Mock
    private IotEventRawRepository iotEventRawRepository;

    @Mock
    private IotMetrics iotMetrics;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private UuidV7Generator uuidV7Generator;

    @Mock
    private CurrentRaidLookupPort currentRaidLookupPort;

    @InjectMocks
    private ReceiveTrashDetectionService sut;

    private static final String DEVICE_ID = "robot-rt-001";
    private static final UUID FIXED_UUID = UUID.fromString("01950000-0000-7000-8000-000000000001");

    @BeforeEach
    void setUp() {
        when(this.uuidV7Generator.next()).thenReturn(FIXED_UUID);
        when(this.currentRaidLookupPort.findCurrentRaidIdByDeviceId(any())).thenReturn(Optional.empty());
        TransactionSynchronizationManager.initSynchronization();
    }

    @AfterEach
    void tearDown() {
        TransactionSynchronizationManager.clearSynchronization();
    }

    /** afterCommit 콜백을 수동 실행한다. */
    private void triggerAfterCommit() {
        TransactionSynchronizationManager.getSynchronizations()
                .forEach(TransactionSynchronization::afterCommit);
    }

    private TrashDetectionPayload buildPayload(final String trashId) {
        return new TrashDetectionPayload(
                trashId,
                4,
                "plastic_bottle",
                new TrashDetectionPayload.PositionPayload("map", 1.24, -0.38, 0.12, "m"),
                new TrashDetectionPayload.SizePayload(0.08, 0.06, 0.21, "m"),
                "detected",
                "mari",
                OffsetDateTime.now(),
                37,
                0.91,
                null
        );
    }

    @Nested
    @DisplayName("Happy Path")
    class HappyPath {

        @Test
        @DisplayName("정상 payload 를 수신하면 MongoDB 와 PostgreSQL 에 각각 저장한다")
        void handle_normalPayload_savesBothStores() {
            // given
            final TrashDetectionPayload payload = buildPayload("trash_20260506_0001");
            doNothing().when(iotEventRawRepository).save(any());
            doNothing().when(trashDetectionRepository).save(any());

            // when
            sut.handle(DEVICE_ID, payload);

            // then
            verify(iotEventRawRepository, times(1)).save(any());
            verify(trashDetectionRepository, times(1)).save(any());
        }

        @Test
        @DisplayName("저장 성공 후 afterCommit 에서 TrashDetectionRecordedEvent 를 발행한다")
        void handle_normalPayload_publishesRecordedEventOnAfterCommit() {
            // given
            final String trashId = "trash_20260506_0001";
            final TrashDetectionPayload payload = buildPayload(trashId);
            final ArgumentCaptor<TrashDetectionRecordedEvent> captor =
                    ArgumentCaptor.forClass(TrashDetectionRecordedEvent.class);

            // when
            sut.handle(DEVICE_ID, payload);
            triggerAfterCommit();

            // then
            verify(eventPublisher, times(1)).publishEvent(captor.capture());
            assertThat(captor.getValue().trashId()).isEqualTo(trashId);
            assertThat(captor.getValue().deviceId()).isEqualTo(DEVICE_ID);
        }

        @Test
        @DisplayName("도메인 엔티티의 trashId 가 payload 와 일치한다")
        void handle_normalPayload_domainEntityHasCorrectTrashId() {
            // given
            final String expectedTrashId = "trash_20260506_0001";
            final TrashDetectionPayload payload = buildPayload(expectedTrashId);
            final ArgumentCaptor<TrashDetection> captor = ArgumentCaptor.forClass(TrashDetection.class);

            // when
            sut.handle(DEVICE_ID, payload);

            // then
            verify(trashDetectionRepository).save(captor.capture());
            assertThat(captor.getValue().getTrashId()).isEqualTo(expectedTrashId);
            assertThat(captor.getValue().getDeviceId()).isEqualTo(DEVICE_ID);
            assertThat(captor.getValue().getClassId()).isEqualTo(4);
            assertThat(captor.getValue().getClassName()).isEqualTo("plastic_bottle");
        }

        @Test
        @DisplayName("class_name 이 없어도 class_id 기준 canonical className 을 저장한다")
        void handle_classNameOmitted_savesCanonicalClassName() {
            // given
            final TrashDetectionPayload payload = new TrashDetectionPayload(
                    "trash_20260506_0005",
                    5,
                    null,
                    new TrashDetectionPayload.PositionPayload("map", 1.24, -0.38, 0.12, "m"),
                    new TrashDetectionPayload.SizePayload(0.08, 0.06, 0.21, "m"),
                    "detected",
                    "mari",
                    OffsetDateTime.now(),
                    37,
                    0.91,
                    null
            );
            final ArgumentCaptor<TrashDetection> captor = ArgumentCaptor.forClass(TrashDetection.class);

            // when
            sut.handle(DEVICE_ID, payload);

            // then
            verify(trashDetectionRepository).save(captor.capture());
            assertThat(captor.getValue().getClassId()).isEqualTo(5);
            assertThat(captor.getValue().getClassName()).isEqualTo("can");
        }
    }

    @Nested
    @DisplayName("Raid resolve")
    class RaidResolve {

        @Test
        @DisplayName("CurrentRaidLookupPort 가 raidId 를 반환하면 도메인 엔티티에 attach 된다")
        void handle_lookupReturnsRaidId_attachesToDomain() {
            // given
            final UUID raidId = UUID.fromString("019e1234-0000-7000-8000-000000000123");
            when(currentRaidLookupPort.findCurrentRaidIdByDeviceId(DEVICE_ID))
                    .thenReturn(Optional.of(raidId));
            final TrashDetectionPayload payload = buildPayload("trash_20260506_0011");
            final ArgumentCaptor<TrashDetection> captor = ArgumentCaptor.forClass(TrashDetection.class);

            // when
            sut.handle(DEVICE_ID, payload);

            // then
            verify(trashDetectionRepository).save(captor.capture());
            assertThat(captor.getValue().getRaidId()).isEqualTo(raidId);
        }

        @Test
        @DisplayName("CurrentRaidLookupPort 가 빈 Optional 을 반환하면 도메인 엔티티의 raidId 는 null 이다")
        void handle_lookupReturnsEmpty_domainHasNullRaidId() {
            // given — setUp 의 default 가 Optional.empty()
            final TrashDetectionPayload payload = buildPayload("trash_20260506_0012");
            final ArgumentCaptor<TrashDetection> captor = ArgumentCaptor.forClass(TrashDetection.class);

            // when
            sut.handle(DEVICE_ID, payload);

            // then
            verify(trashDetectionRepository).save(captor.capture());
            assertThat(captor.getValue().getRaidId()).isNull();
        }
    }

    @Nested
    @DisplayName("Edge Case")
    class EdgeCase {

        @Test
        @DisplayName("size 가 null 인 payload 도 정상 처리한다")
        void handle_nullSize_savesWithoutSize() {
            // given
            final TrashDetectionPayload payloadWithNullSize = new TrashDetectionPayload(
                    "trash_20260506_0002",
                    5,
                    "can",
                    new TrashDetectionPayload.PositionPayload("map", 0.0, 0.0, 0.0, "m"),
                    null,
                    "tracked",
                    null,
                    OffsetDateTime.now(),
                    null,
                    0.75,
                    null
            );
            final ArgumentCaptor<TrashDetection> captor = ArgumentCaptor.forClass(TrashDetection.class);

            // when
            sut.handle(DEVICE_ID, payloadWithNullSize);

            // then
            verify(trashDetectionRepository).save(captor.capture());
            assertThat(captor.getValue().getSize()).isNull();
        }
    }

    @Nested
    @DisplayName("Negative Test — dedup / rollback / best-effort")
    class NegativeTest {

        @Test
        @DisplayName("afterCommit 을 실행하지 않으면 recorded 이벤트가 발행되지 않는다 (rollback 시뮬레이션)")
        void handle_withoutAfterCommit_noEventPublished() {
            // given
            final TrashDetectionPayload payload = buildPayload("trash_20260506_0009");

            // when — afterCommit 미실행
            sut.handle(DEVICE_ID, payload);

            // then
            verify(eventPublisher, never()).publishEvent(any(TrashDetectionRecordedEvent.class));
        }

        @Test
        @DisplayName("MongoDB 저장 실패 시에도 PostgreSQL 도메인 저장은 수행한다 (best-effort)")
        void handle_mongoFails_stillSavesDomain() {
            // given
            final TrashDetectionPayload payload = buildPayload("trash_20260506_0003");
            doThrow(new RuntimeException("Mongo connection failed")).when(iotEventRawRepository).save(any());

            // when
            sut.handle(DEVICE_ID, payload);

            // then
            verify(trashDetectionRepository, times(1)).save(any());
        }

        @Test
        @DisplayName("trash_id 중복(DataIntegrityViolationException) 시 dedup 로 무시하고 recorded 이벤트를 등록하지 않는다")
        void handle_duplicateTrashId_silentlyDedupAndNoSynchronizationRegistered() {
            // given
            final TrashDetectionPayload payload = buildPayload("trash_20260506_0001");
            doThrow(new DataIntegrityViolationException("duplicate trash_id"))
                    .when(trashDetectionRepository).save(any());

            // when
            org.junit.jupiter.api.Assertions.assertDoesNotThrow(() -> sut.handle(DEVICE_ID, payload));
            triggerAfterCommit();

            // then — dedup 시 recorded 이벤트 미발행
            verify(eventPublisher, never()).publishEvent(any(TrashDetectionRecordedEvent.class));
            verify(iotMetrics, times(1)).incDedup("sensor");
        }

        @Test
        @DisplayName("FIXED_UUID 를 두 번 발급하여 MongoDB doc 과 도메인 엔티티에 각각 할당한다")
        void handle_uuidGeneratorCalledTwice() {
            // given
            final TrashDetectionPayload payload = buildPayload("trash_20260506_0004");

            // when
            sut.handle(DEVICE_ID, payload);

            // then — mongo 용 1회 + 도메인 용 1회 = 2회
            verify(uuidV7Generator, times(2)).next();
        }
    }
}
