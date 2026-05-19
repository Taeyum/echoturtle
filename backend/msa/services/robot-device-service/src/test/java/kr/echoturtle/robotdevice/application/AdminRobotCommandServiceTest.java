package kr.echoturtle.robotdevice.application;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import kr.echoturtle.common.event.OutboxPublisher;
import kr.echoturtle.common.web.BusinessException;
import kr.echoturtle.robotdevice.application.dto.SendRobotCommandRequest;
import kr.echoturtle.robotdevice.application.dto.SendRobotCommandResponse;
import kr.echoturtle.robotdevice.domain.RobotDevice;
import kr.echoturtle.robotdevice.domain.RobotDeviceErrorCode;
import kr.echoturtle.robotdevice.domain.RobotDeviceStatus;
import kr.echoturtle.robotdevice.infrastructure.persistence.RobotDeviceRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link AdminRobotCommandService} 단위 테스트.
 *
 * <p>9종 명령(잿슨 wire-format 정합) 기준으로 Happy:Edge:Negative = 40:30:30 으로 케이스를 분배한다.</p>
 *
 * @since 2026-05-18
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("AdminRobotCommandService 단위 테스트")
class AdminRobotCommandServiceTest {

    @Mock
    RobotDeviceRepository robotDeviceRepository;

    @Mock
    OutboxPublisher outboxPublisher;

    final Clock fixedClock = Clock.fixed(Instant.parse("2026-05-18T00:00:00Z"), ZoneOffset.UTC);

    AdminRobotCommandService sut;

    RobotDevice dummyDevice;

    @BeforeEach
    void setUp() {
        this.sut = new AdminRobotCommandService(
                this.robotDeviceRepository,
                this.outboxPublisher,
                this.fixedClock
        );
        this.dummyDevice = RobotDevice.builder()
                .id(UUID.randomUUID())
                .robotCode("TURTLE-001")
                .serialNumber("SN-001")
                .name("거북이1호")
                .status(RobotDeviceStatus.IDLE)
                .build();
    }

    @Nested
    @DisplayName("sendCommand() — 명령 발행")
    class SendCommand {

        // =========================================================
        // Happy Path (40%)
        // =========================================================

        @Test
        @DisplayName("Happy: 유효한 STOP 명령 발행 시 ACCEPTED 응답을 반환한다")
        void happy_validStop_returnsAccepted() {
            // Given
            when(robotDeviceRepository.findByRobotCode("TURTLE-001"))
                    .thenReturn(Optional.of(dummyDevice));
            doNothing().when(outboxPublisher).publish(anyString(), anyString(), anyString(), any(), anyString(), any(), any());
            final String commandId = UUID.randomUUID().toString();

            // When
            final SendRobotCommandResponse result = sut.sendCommand(
                    "TURTLE-001",
                    commandId,
                    new SendRobotCommandRequest("STOP", null)
            );

            // Then
            assertThat(result.status()).isEqualTo(SendRobotCommandResponse.STATUS_ACCEPTED);
            assertThat(result.commandId()).isEqualTo(commandId);
            assertThat(result.robotId()).isEqualTo("TURTLE-001");
            assertThat(result.command()).isEqualTo("STOP");
            verify(outboxPublisher).publish(anyString(), anyString(), anyString(), any(), anyString(), any(), any());
        }

        @Test
        @DisplayName("Happy: START_PATROL 명령 — 필수 파라미터 없는 명령은 params null 로 발행 가능하다")
        void happy_startPatrolCommand_nullParams_publishedSuccessfully() {
            // Given
            when(robotDeviceRepository.findByRobotCode("TURTLE-001"))
                    .thenReturn(Optional.of(dummyDevice));
            doNothing().when(outboxPublisher).publish(anyString(), anyString(), anyString(), any(), anyString(), any(), any());

            // When
            final SendRobotCommandResponse result = sut.sendCommand(
                    "TURTLE-001",
                    "cmd-id-001",
                    new SendRobotCommandRequest("START_PATROL", null)
            );

            // Then
            assertThat(result.command()).isEqualTo("START_PATROL");
            assertThat(result.status()).isEqualTo(SendRobotCommandResponse.STATUS_ACCEPTED);
        }

        @Test
        @DisplayName("Happy: END_PLOGGING 명령 — params null 로 발행 가능하다")
        void happy_endPlogging_nullParams_publishedSuccessfully() {
            // Given
            when(robotDeviceRepository.findByRobotCode("TURTLE-001"))
                    .thenReturn(Optional.of(dummyDevice));
            doNothing().when(outboxPublisher).publish(anyString(), anyString(), anyString(), any(), anyString(), any(), any());

            // When
            final SendRobotCommandResponse result = sut.sendCommand(
                    "TURTLE-001",
                    "cmd-end-001",
                    new SendRobotCommandRequest("END_PLOGGING", null)
            );

            // Then
            assertThat(result.command()).isEqualTo("END_PLOGGING");
            assertThat(result.status()).isEqualTo(SendRobotCommandResponse.STATUS_ACCEPTED);
        }

        @Test
        @DisplayName("Happy: EXPRESS 명령 — preset_id 파라미터 포함 시 정상 발행한다")
        void happy_express_withPresetId_publishedSuccessfully() {
            // Given
            when(robotDeviceRepository.findByRobotCode("TURTLE-001"))
                    .thenReturn(Optional.of(dummyDevice));
            doNothing().when(outboxPublisher).publish(anyString(), anyString(), anyString(), any(), anyString(), any(), any());

            // When
            final SendRobotCommandResponse result = sut.sendCommand(
                    "TURTLE-001",
                    "cmd-express-001",
                    new SendRobotCommandRequest("EXPRESS", Map.of("preset_id", "wave_hello"))
            );

            // Then
            assertThat(result.command()).isEqualTo("EXPRESS");
            assertThat(result.status()).isEqualTo(SendRobotCommandResponse.STATUS_ACCEPTED);
        }

        // =========================================================
        // Edge Case (30%)
        // =========================================================

        @Test
        @DisplayName("Edge: X-Idempotency-Key 로 제공된 commandId 가 응답에 그대로 반영된다")
        void edge_providedCommandId_reflectedInResponse() {
            // Given
            when(robotDeviceRepository.findByRobotCode("TURTLE-001"))
                    .thenReturn(Optional.of(dummyDevice));
            doNothing().when(outboxPublisher).publish(anyString(), anyString(), anyString(), any(), anyString(), any(), any());
            final String fixedCommandId = "fixed-idempotency-key-001";

            // When
            final SendRobotCommandResponse result = sut.sendCommand(
                    "TURTLE-001",
                    fixedCommandId,
                    new SendRobotCommandRequest("EMERGENCY_STOP", null)
            );

            // Then
            assertThat(result.commandId()).isEqualTo(fixedCommandId);
        }

        @Test
        @DisplayName("Edge: SET_MODE_MANUAL 명령 — 필수 파라미터 없이 발행 가능하다")
        void edge_setModeManual_noParams_publishedSuccessfully() {
            // Given
            when(robotDeviceRepository.findByRobotCode("TURTLE-001"))
                    .thenReturn(Optional.of(dummyDevice));
            doNothing().when(outboxPublisher).publish(anyString(), anyString(), anyString(), any(), anyString(), any(), any());

            // When
            final SendRobotCommandResponse result = sut.sendCommand(
                    "TURTLE-001",
                    "cmd-mode-manual-001",
                    new SendRobotCommandRequest("SET_MODE_MANUAL", null)
            );

            // Then
            assertThat(result.command()).isEqualTo("SET_MODE_MANUAL");
        }

        @Test
        @DisplayName("Edge: SET_MODE_AUTO 명령 — 필수 파라미터 없이 발행 가능하다")
        void edge_setModeAuto_noParams_publishedSuccessfully() {
            // Given
            when(robotDeviceRepository.findByRobotCode("TURTLE-001"))
                    .thenReturn(Optional.of(dummyDevice));
            doNothing().when(outboxPublisher).publish(anyString(), anyString(), anyString(), any(), anyString(), any(), any());

            // When
            final SendRobotCommandResponse result = sut.sendCommand(
                    "TURTLE-001",
                    "cmd-mode-auto-001",
                    new SendRobotCommandRequest("SET_MODE_AUTO", null)
            );

            // Then
            assertThat(result.command()).isEqualTo("SET_MODE_AUTO");
        }

        @Test
        @DisplayName("Edge: RETURN_TO_POINT 명령 — 필수 파라미터 없이 발행 가능하다")
        void edge_returnToPoint_noParams_publishedSuccessfully() {
            // Given
            when(robotDeviceRepository.findByRobotCode("TURTLE-001"))
                    .thenReturn(Optional.of(dummyDevice));
            doNothing().when(outboxPublisher).publish(anyString(), anyString(), anyString(), any(), anyString(), any(), any());

            // When
            final SendRobotCommandResponse result = sut.sendCommand(
                    "TURTLE-001",
                    "cmd-return-001",
                    new SendRobotCommandRequest("RETURN_TO_POINT", null)
            );

            // Then
            assertThat(result.command()).isEqualTo("RETURN_TO_POINT");
        }

        // =========================================================
        // Negative Test (30%)
        // =========================================================

        @Test
        @DisplayName("Negative: 존재하지 않는 robotId 로 요청 시 DEVICE_NOT_FOUND 예외를 던진다")
        void negative_unknownRobotId_throwsDeviceNotFound() {
            // Given
            when(robotDeviceRepository.findByRobotCode("UNKNOWN-ROBOT"))
                    .thenReturn(Optional.empty());

            // When & Then
            assertThatThrownBy(() -> sut.sendCommand(
                    "UNKNOWN-ROBOT",
                    UUID.randomUUID().toString(),
                    new SendRobotCommandRequest("STOP", null)
            ))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(RobotDeviceErrorCode.DEVICE_NOT_FOUND));
            verify(outboxPublisher, never()).publish(anyString(), anyString(), anyString(), any(), anyString(), any(), any());
        }

        @Test
        @DisplayName("Negative: 지원하지 않는 command 유형 시 UNSUPPORTED_COMMAND 예외를 던진다")
        void negative_unsupportedCommand_throwsUnsupportedCommand() {
            // Given
            when(robotDeviceRepository.findByRobotCode("TURTLE-001"))
                    .thenReturn(Optional.of(dummyDevice));

            // When & Then
            assertThatThrownBy(() -> sut.sendCommand(
                    "TURTLE-001",
                    UUID.randomUUID().toString(),
                    new SendRobotCommandRequest("CLEAN_TRASH", null)
            ))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(RobotDeviceErrorCode.UNSUPPORTED_COMMAND));
            verify(outboxPublisher, never()).publish(anyString(), anyString(), anyString(), any(), anyString(), any(), any());
        }

        @Test
        @DisplayName("Negative: 구버전 START 명령 전달 시 UNSUPPORTED_COMMAND 예외를 던진다")
        void negative_legacyStart_throwsUnsupportedCommand() {
            // Given
            when(robotDeviceRepository.findByRobotCode("TURTLE-001"))
                    .thenReturn(Optional.of(dummyDevice));

            // When & Then
            assertThatThrownBy(() -> sut.sendCommand(
                    "TURTLE-001",
                    UUID.randomUUID().toString(),
                    new SendRobotCommandRequest("START", null)
            ))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(RobotDeviceErrorCode.UNSUPPORTED_COMMAND));
        }

        @Test
        @DisplayName("Negative: EXPRESS 명령에 preset_id 누락 시 MISSING_COMMAND_PARAMS 예외를 던진다")
        void negative_express_missingPresetId_throwsMissingParams() {
            // Given
            when(robotDeviceRepository.findByRobotCode("TURTLE-001"))
                    .thenReturn(Optional.of(dummyDevice));

            // When & Then
            assertThatThrownBy(() -> sut.sendCommand(
                    "TURTLE-001",
                    UUID.randomUUID().toString(),
                    new SendRobotCommandRequest("EXPRESS", Map.of())
            ))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(RobotDeviceErrorCode.MISSING_COMMAND_PARAMS));
        }

        @Test
        @DisplayName("Negative: robotId 가 null 이면 IllegalArgumentException 을 던진다")
        void negative_nullRobotId_throwsIllegalArgumentException() {
            // When & Then
            assertThatThrownBy(() -> sut.sendCommand(
                    null,
                    UUID.randomUUID().toString(),
                    new SendRobotCommandRequest("STOP", null)
            ))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("Negative: commandId 가 빈 문자열이면 IllegalArgumentException 을 던진다")
        void negative_blankCommandId_throwsIllegalArgumentException() {
            // When & Then
            assertThatThrownBy(() -> sut.sendCommand(
                    "TURTLE-001",
                    "   ",
                    new SendRobotCommandRequest("STOP", null)
            ))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }
}
