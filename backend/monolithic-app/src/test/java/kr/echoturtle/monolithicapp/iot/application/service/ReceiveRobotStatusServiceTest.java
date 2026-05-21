package kr.echoturtle.monolithicapp.iot.application.service;

import kr.echoturtle.monolithicapp.common.persistence.UuidV7Generator;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.RobotStatusPayload;
import kr.echoturtle.monolithicapp.iot.application.event.recorded.RobotStatusRecordedEvent;
import kr.echoturtle.monolithicapp.iot.application.port.out.IotEventRawRepository;
import kr.echoturtle.monolithicapp.iot.application.port.out.RobotStatusRepository;
import kr.echoturtle.monolithicapp.iot.domain.RobotStatus;
import kr.echoturtle.monolithicapp.iot.domain.vo.RobotState;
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
 * ReceiveRobotStatusService 단위 테스트.
 *
 * <p>정상 status / LWT-DISCONNECTED statusOrderedAt 분기 / commit 후 recorded 이벤트 발행을 검증한다.</p>
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("ReceiveRobotStatusService")
class ReceiveRobotStatusServiceTest {

    @Mock
    private RobotStatusRepository robotStatusRepository;

    @Mock
    private IotEventRawRepository iotEventRawRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private UuidV7Generator uuidV7Generator;

    @InjectMocks
    private ReceiveRobotStatusService sut;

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

    /** afterCommit 콜백을 수동 실행한다. */
    private void triggerAfterCommit() {
        TransactionSynchronizationManager.getSynchronizations()
                .forEach(TransactionSynchronization::afterCommit);
    }

    @Nested
    @DisplayName("Happy Path — 정상 status")
    class HappyPath {

        @Test
        @DisplayName("정상 status 는 statusOrderedAt 이 observedAt 과 동일하게 설정된다")
        void handle_normalStatus_statusOrderedAtEqualsObservedAt() {
            // given
            final OffsetDateTime observedAt = OffsetDateTime.now().minusSeconds(2);
            final RobotStatusPayload payload = new RobotStatusPayload("robot-001", "IDLE", 85, observedAt);
            final ArgumentCaptor<RobotStatus> captor = ArgumentCaptor.forClass(RobotStatus.class);

            // when
            sut.handle(DEVICE_ID, payload);

            // then
            verify(robotStatusRepository).upsert(captor.capture());
            final RobotStatus saved = captor.getValue();
            assertThat(saved.getState()).isEqualTo(RobotState.IDLE);
            assertThat(saved.getStatusOrderedAt()).isEqualTo(observedAt);
            assertThat(saved.getObservedAt()).isEqualTo(observedAt);
        }

        @Test
        @DisplayName("정상 status 수신 후 afterCommit 에서 RobotStatusRecordedEvent 를 발행한다")
        void handle_normalStatus_publishesRecordedEventOnAfterCommit() {
            // given
            final OffsetDateTime observedAt = OffsetDateTime.now().minusSeconds(1);
            final RobotStatusPayload payload = new RobotStatusPayload("robot-001", "MOVING", 70, observedAt);
            final ArgumentCaptor<RobotStatusRecordedEvent> captor =
                    ArgumentCaptor.forClass(RobotStatusRecordedEvent.class);

            // when
            sut.handle(DEVICE_ID, payload);
            triggerAfterCommit();

            // then
            verify(eventPublisher, times(1)).publishEvent(captor.capture());
            assertThat(captor.getValue().deviceId()).isEqualTo(DEVICE_ID);
            assertThat(captor.getValue().robotState()).isEqualTo("MOVING");
            assertThat(captor.getValue().statusOrderedAt()).isEqualTo(observedAt);
        }
    }

    @Nested
    @DisplayName("Edge Case — LWT/DISCONNECTED statusOrderedAt 분기")
    class LwtScenario {

        @Test
        @DisplayName("DISCONNECTED(LWT) 수신 시 statusOrderedAt 은 receivedAt 과 동일하게 설정된다")
        void handle_disconnectedLwt_statusOrderedAtEqualsReceivedAt() {
            // given
            final OffsetDateTime observedAt = OffsetDateTime.now().minusMinutes(10);
            final RobotStatusPayload payload = new RobotStatusPayload("robot-001", "DISCONNECTED", null, observedAt);
            final ArgumentCaptor<RobotStatus> captor = ArgumentCaptor.forClass(RobotStatus.class);

            // when
            sut.handle(DEVICE_ID, payload);

            // then
            verify(robotStatusRepository).upsert(captor.capture());
            final RobotStatus saved = captor.getValue();
            assertThat(saved.getState()).isEqualTo(RobotState.DISCONNECTED);
            // DISCONNECTED: statusOrderedAt = receivedAt (observedAt 과 달라야 함)
            assertThat(saved.getStatusOrderedAt()).isNotEqualTo(observedAt);
            assertThat(saved.getStatusOrderedAt()).isEqualTo(saved.getReceivedAt());
        }

        @Test
        @DisplayName("DISCONNECTED 이벤트의 recorded event 에서 statusOrderedAt 이 receivedAt 과 일치한다")
        void handle_disconnectedLwt_recordedEventStatusOrderedAtEqualsReceivedAt() {
            // given
            final OffsetDateTime observedAt = OffsetDateTime.now().minusMinutes(5);
            final RobotStatusPayload payload = new RobotStatusPayload("robot-001", "DISCONNECTED", null, observedAt);
            final ArgumentCaptor<RobotStatusRecordedEvent> eventCaptor =
                    ArgumentCaptor.forClass(RobotStatusRecordedEvent.class);
            final ArgumentCaptor<RobotStatus> domainCaptor = ArgumentCaptor.forClass(RobotStatus.class);

            // when
            sut.handle(DEVICE_ID, payload);
            triggerAfterCommit();

            // then
            verify(eventPublisher).publishEvent(eventCaptor.capture());
            verify(robotStatusRepository).upsert(domainCaptor.capture());
            final RobotStatusRecordedEvent event = eventCaptor.getValue();
            final RobotStatus domain = domainCaptor.getValue();
            assertThat(event.statusOrderedAt()).isEqualTo(domain.getStatusOrderedAt());
            assertThat(event.statusOrderedAt()).isEqualTo(domain.getReceivedAt());
        }

        @Test
        @DisplayName("batteryPct 가 null 인 DISCONNECTED 상태도 정상 처리한다")
        void handle_disconnectedNullBattery_processesNormally() {
            // given
            final RobotStatusPayload payload = new RobotStatusPayload(
                    "robot-001", "DISCONNECTED", null, OffsetDateTime.now());
            final ArgumentCaptor<RobotStatus> captor = ArgumentCaptor.forClass(RobotStatus.class);

            // when
            sut.handle(DEVICE_ID, payload);

            // then
            verify(robotStatusRepository).upsert(captor.capture());
            assertThat(captor.getValue().getBatteryPct()).isNull();
        }
    }

    @Nested
    @DisplayName("Negative Test — rollback 시 이벤트 미발행 / best-effort")
    class NegativeTest {

        @Test
        @DisplayName("afterCommit 을 실행하지 않으면 recorded 이벤트가 발행되지 않는다 (rollback 시뮬레이션)")
        void handle_withoutAfterCommit_noEventPublished() {
            // given
            final RobotStatusPayload payload = new RobotStatusPayload("robot-001", "IDLE", 90, OffsetDateTime.now());

            // when — afterCommit 미실행 (rollback 시나리오)
            sut.handle(DEVICE_ID, payload);

            // then
            verify(eventPublisher, never()).publishEvent(any(RobotStatusRecordedEvent.class));
        }

        @Test
        @DisplayName("MongoDB 저장 실패 시에도 PG UPSERT 와 afterCommit 이벤트 등록은 수행된다 (best-effort)")
        void handle_mongoFails_stillUpsertsDomainAndRegistersSynchronization() {
            // given
            final RobotStatusPayload payload = new RobotStatusPayload("robot-001", "IDLE", 90, OffsetDateTime.now());
            doThrow(new RuntimeException("Mongo connection failed")).when(iotEventRawRepository).save(any());

            // when
            sut.handle(DEVICE_ID, payload);

            // then
            verify(robotStatusRepository, times(1)).upsert(any());
            assertThat(TransactionSynchronizationManager.getSynchronizations()).isNotEmpty();
        }
    }
}
