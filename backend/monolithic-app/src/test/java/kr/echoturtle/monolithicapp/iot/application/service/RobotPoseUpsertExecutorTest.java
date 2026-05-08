package kr.echoturtle.monolithicapp.iot.application.service;

import kr.echoturtle.monolithicapp.common.persistence.UuidV7Generator;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.RobotPosePayload;
import kr.echoturtle.monolithicapp.iot.application.event.recorded.RobotPositionRecordedEvent;
import kr.echoturtle.monolithicapp.iot.application.port.out.IotEventRawRepository;
import kr.echoturtle.monolithicapp.iot.application.port.out.RobotPositionRepository;
import kr.echoturtle.monolithicapp.iot.domain.RobotPosition;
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
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.OffsetDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * RobotPoseUpsertExecutor 단위 테스트.
 *
 * <p>MongoDB best-effort 저장 / PG UPSERT / commit 후 recorded 이벤트 발행을 검증한다.</p>
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("RobotPoseUpsertExecutor")
class RobotPoseUpsertExecutorTest {

    @Mock
    private RobotPositionRepository robotPositionRepository;

    @Mock
    private IotEventRawRepository iotEventRawRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private UuidV7Generator uuidV7Generator;

    @InjectMocks
    private RobotPoseUpsertExecutor sut;

    private static final String DEVICE_ID = "robot-rt-001";
    private static final UUID FIXED_UUID = UUID.fromString("01950000-0000-7000-8000-000000000001");

    @BeforeEach
    void setUp() {
        when(this.uuidV7Generator.next()).thenReturn(FIXED_UUID);
        TransactionSynchronizationManager.initSynchronization();
    }

    @AfterEach
    void tearDown() {
        TransactionSynchronizationManager.clearSynchronization();
    }

    private RobotPosePayload buildPayload(final Double yaw) {
        return new RobotPosePayload("robot-001", "map", 1.24, -0.38, 0.0, yaw, OffsetDateTime.now());
    }

    @Nested
    @DisplayName("Happy Path — MongoDB + PG 저장 + afterCommit 이벤트")
    class HappyPath {

        @Test
        @DisplayName("정상 payload 수신 시 MongoDB 와 PG 에 각각 저장한다")
        void upsert_normalPayload_savesBothStores() {
            // given
            final RobotPosePayload payload = buildPayload(0.5);

            // when
            sut.upsert(DEVICE_ID, payload);

            // then
            verify(iotEventRawRepository, times(1)).save(any());
            verify(robotPositionRepository, times(1)).upsert(any());
        }

        @Test
        @DisplayName("PG UPSERT 후 afterCommit 에서 RobotPositionRecordedEvent 를 발행한다")
        void upsert_normalPayload_publishesRecordedEventOnAfterCommit() {
            // given
            final OffsetDateTime observedAt = OffsetDateTime.now().minusSeconds(1);
            final RobotPosePayload payload = new RobotPosePayload(
                    "robot-001", "map", 1.0, 2.0, 0.0, 0.3, observedAt);
            final ArgumentCaptor<RobotPositionRecordedEvent> captor =
                    ArgumentCaptor.forClass(RobotPositionRecordedEvent.class);

            // when
            sut.upsert(DEVICE_ID, payload);
            // afterCommit 수동 실행
            TransactionSynchronizationManager.getSynchronizations()
                    .forEach(TransactionSynchronization::afterCommit);

            // then
            verify(eventPublisher, times(1)).publishEvent(captor.capture());
            assertThat(captor.getValue().deviceId()).isEqualTo(DEVICE_ID);
            assertThat(captor.getValue().observedAt()).isEqualTo(observedAt);
        }

        @Test
        @DisplayName("도메인 엔티티의 deviceId 와 좌표가 payload 와 일치한다")
        void upsert_normalPayload_domainEntityMatchesPayload() {
            // given
            final RobotPosePayload payload = new RobotPosePayload(
                    "robot-001", "map", 3.14, 2.71, 0.5, 1.57, OffsetDateTime.now());
            final ArgumentCaptor<RobotPosition> captor = ArgumentCaptor.forClass(RobotPosition.class);

            // when
            sut.upsert(DEVICE_ID, payload);

            // then
            verify(robotPositionRepository).upsert(captor.capture());
            assertThat(captor.getValue().getDeviceId()).isEqualTo(DEVICE_ID);
            assertThat(captor.getValue().getX()).isEqualTo(3.14);
            assertThat(captor.getValue().getY()).isEqualTo(2.71);
        }
    }

    @Nested
    @DisplayName("Edge Case — yaw null")
    class EdgeCase {

        @Test
        @DisplayName("yaw 가 null 인 payload 도 정상 처리한다")
        void upsert_nullYaw_processedNormally() {
            // given
            final RobotPosePayload payload = buildPayload(null);
            final ArgumentCaptor<RobotPosition> captor = ArgumentCaptor.forClass(RobotPosition.class);

            // when
            sut.upsert(DEVICE_ID, payload);

            // then
            verify(robotPositionRepository).upsert(captor.capture());
            assertThat(captor.getValue().getYaw()).isNull();
        }
    }

    @Nested
    @DisplayName("Negative Test — best-effort / rollback 시 이벤트 미발행")
    class NegativeTest {

        @Test
        @DisplayName("MongoDB 저장 실패 시에도 PG UPSERT 는 수행된다 (best-effort)")
        void upsert_mongoFails_stillUpsertsPosition() {
            // given
            final RobotPosePayload payload = buildPayload(0.5);
            doThrow(new RuntimeException("Mongo connection failed")).when(iotEventRawRepository).save(any());

            // when
            sut.upsert(DEVICE_ID, payload);

            // then
            verify(robotPositionRepository, times(1)).upsert(any());
        }

        @Test
        @DisplayName("afterCommit 을 실행하지 않으면 recorded 이벤트가 발행되지 않는다 (rollback 시뮬레이션)")
        void upsert_withoutAfterCommit_noEventPublished() {
            // given
            final RobotPosePayload payload = buildPayload(0.5);

            // when — afterCommit 미실행 (rollback 시나리오)
            sut.upsert(DEVICE_ID, payload);

            // then
            verify(eventPublisher, never()).publishEvent(any(RobotPositionRecordedEvent.class));
        }
    }
}
