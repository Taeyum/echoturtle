package kr.echoturtle.monolithicapp.iot.application.service;

import kr.echoturtle.monolithicapp.common.persistence.UuidV7Generator;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.CommandAckPayload;
import kr.echoturtle.monolithicapp.iot.application.event.recorded.RobotCommandAckRecordedEvent;
import kr.echoturtle.monolithicapp.iot.application.port.out.IotEventRawRepository;
import kr.echoturtle.monolithicapp.iot.application.port.out.RobotCommandAckRepository;
import kr.echoturtle.monolithicapp.iot.domain.CommandAck;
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
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * ReceiveCommandAckService 단위 테스트.
 *
 * <p>PG ACK 저장 / dedup / commit 후 recorded 이벤트 발행을 검증한다.</p>
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("ReceiveCommandAckService")
class ReceiveCommandAckServiceTest {

    @Mock
    private RobotCommandAckRepository robotCommandAckRepository;

    @Mock
    private IotEventRawRepository iotEventRawRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private UuidV7Generator uuidV7Generator;

    @InjectMocks
    private ReceiveCommandAckService sut;

    private static final String DEVICE_ID = "robot-rt-001";
    private static final String COMMAND_ID = "01950000-0000-7000-8000-000000000001";
    private static final UUID FIXED_UUID = UUID.fromString(COMMAND_ID);

    @BeforeEach
    void setUp() {
        when(this.uuidV7Generator.next()).thenReturn(FIXED_UUID);
        // TransactionSynchronizationManager 활성화 (단위 테스트에서 afterCommit 즉시 실행)
        TransactionSynchronizationManager.initSynchronization();
    }

    @AfterEach
    void tearDown() {
        // afterCommit 콜백을 수동 실행한 뒤 정리
        TransactionSynchronizationManager.getSynchronizations()
                .forEach(TransactionSynchronization::afterCommit);
        TransactionSynchronizationManager.clearSynchronization();
    }

    private CommandAckPayload buildPayload(final String commandId, final String result) {
        return new CommandAckPayload(commandId, "robot-001", result, null, OffsetDateTime.now());
    }

    @Nested
    @DisplayName("Happy Path — ACK PG 저장 + recorded 이벤트 발행")
    class HappyPath {

        @Test
        @DisplayName("정상 ACK 수신 시 MongoDB 와 PG 에 각각 저장한다")
        void handle_normalAck_savesBothStores() {
            // given
            when(robotCommandAckRepository.saveIfAbsent(any())).thenReturn(true);
            final CommandAckPayload payload = buildPayload(COMMAND_ID, "ACK");

            // when
            sut.handle(DEVICE_ID, payload);

            // then
            verify(iotEventRawRepository, times(1)).save(any());
            verify(robotCommandAckRepository, times(1)).saveIfAbsent(any());
        }

        @Test
        @DisplayName("PG 저장 성공(true) 후 afterCommit 에서 RobotCommandAckRecordedEvent 를 발행한다")
        void handle_normalAck_publishesRecordedEventOnAfterCommit() {
            // given
            when(robotCommandAckRepository.saveIfAbsent(any())).thenReturn(true);
            final CommandAckPayload payload = buildPayload(COMMAND_ID, "ACK");
            final ArgumentCaptor<RobotCommandAckRecordedEvent> captor =
                    ArgumentCaptor.forClass(RobotCommandAckRecordedEvent.class);

            // when
            sut.handle(DEVICE_ID, payload);
            // afterCommit 수동 실행
            TransactionSynchronizationManager.getSynchronizations()
                    .forEach(TransactionSynchronization::afterCommit);

            // then
            verify(eventPublisher, times(1)).publishEvent(captor.capture());
            final RobotCommandAckRecordedEvent event = captor.getValue();
            assertThat(event.commandId()).isEqualTo(UUID.fromString(COMMAND_ID));
            assertThat(event.deviceId()).isEqualTo(DEVICE_ID);
            assertThat(event.result()).isEqualTo("ACK");
        }

        @Test
        @DisplayName("NACK 결과도 동일하게 처리된다")
        void handle_nackResult_processedNormally() {
            // given
            when(robotCommandAckRepository.saveIfAbsent(any())).thenReturn(true);
            final CommandAckPayload payload = buildPayload(COMMAND_ID, "NACK");

            // when
            sut.handle(DEVICE_ID, payload);

            // then
            final ArgumentCaptor<CommandAck> captor = ArgumentCaptor.forClass(CommandAck.class);
            verify(robotCommandAckRepository).saveIfAbsent(captor.capture());
            assertThat(captor.getValue().getResult()).isEqualTo("NACK");
        }
    }

    @Nested
    @DisplayName("Edge Case — reason null")
    class EdgeCase {

        @Test
        @DisplayName("reason 이 null 인 ACK payload 도 정상 처리한다")
        void handle_nullReason_processedNormally() {
            // given
            when(robotCommandAckRepository.saveIfAbsent(any())).thenReturn(true);
            final CommandAckPayload payload = new CommandAckPayload(
                    COMMAND_ID, "robot-001", "ACK", null, OffsetDateTime.now());

            // when / then
            assertDoesNotThrow(() -> sut.handle(DEVICE_ID, payload));
            verify(robotCommandAckRepository, times(1)).saveIfAbsent(any());
        }
    }

    @Nested
    @DisplayName("Negative Test — dedup / best-effort")
    class NegativeTest {

        @Test
        @DisplayName("saveIfAbsent 가 false 반환(dedup) 시 recorded 이벤트를 등록하지 않는다")
        void handle_duplicateCommandId_noSynchronizationRegistered() {
            // given
            when(robotCommandAckRepository.saveIfAbsent(any())).thenReturn(false);
            final CommandAckPayload payload = buildPayload(COMMAND_ID, "ACK");

            // when
            assertDoesNotThrow(() -> sut.handle(DEVICE_ID, payload));
            // afterCommit 수동 실행
            TransactionSynchronizationManager.getSynchronizations()
                    .forEach(TransactionSynchronization::afterCommit);

            // then — dedup 시 recorded 이벤트 미발행
            verify(eventPublisher, never()).publishEvent(any(RobotCommandAckRecordedEvent.class));
        }

        @Test
        @DisplayName("MongoDB 저장 실패 시에도 PG 저장과 recorded 이벤트 등록은 수행된다 (best-effort)")
        void handle_mongoFails_stillSavesPgAndRegistersSynchronization() {
            // given
            when(robotCommandAckRepository.saveIfAbsent(any())).thenReturn(true);
            doThrow(new RuntimeException("Mongo connection failed")).when(iotEventRawRepository).save(any());
            final CommandAckPayload payload = buildPayload(COMMAND_ID, "ACK");

            // when
            sut.handle(DEVICE_ID, payload);

            // then — PG 저장 호출 + synchronization 등록됨
            verify(robotCommandAckRepository, times(1)).saveIfAbsent(any());
            assertThat(TransactionSynchronizationManager.getSynchronizations()).isNotEmpty();
        }
    }
}
