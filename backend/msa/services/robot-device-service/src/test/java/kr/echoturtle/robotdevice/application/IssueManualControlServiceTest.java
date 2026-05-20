package kr.echoturtle.robotdevice.application;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import kr.echoturtle.common.event.OutboxPublisher;
import kr.echoturtle.common.web.BusinessException;
import kr.echoturtle.robotdevice.application.port.in.IssueManualControlUseCase;
import kr.echoturtle.robotdevice.application.port.in.IssueManualControlUseCase.IssueManualControlCommand;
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
 * {@link IssueManualControlService} 단위 테스트.
 *
 * <p>Happy:Edge:Negative = 40:30:30 비율로 케이스를 분배한다.</p>
 *
 * @since 2026-05-19
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("IssueManualControlService 단위 테스트")
class IssueManualControlServiceTest {

    @Mock
    RobotDeviceRepository robotDeviceRepository;

    @Mock
    OutboxPublisher outboxPublisher;

    final Clock fixedClock = Clock.fixed(Instant.parse("2026-05-19T00:00:00Z"), ZoneOffset.UTC);

    IssueManualControlService sut;

    RobotDevice dummyDevice;

    @BeforeEach
    void setUp() {
        this.sut = new IssueManualControlService(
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
    @DisplayName("issue() — 수동 제어 명령 발행")
    class Issue {

        @Test
        @DisplayName("Happy: 정상 범위 linear_x/angular_z 발행 시 ACCEPTED 응답을 반환한다")
        void happy_validSpeeds_returnsAccepted() {
            // Given
            when(robotDeviceRepository.findByRobotCode("TURTLE-001"))
                    .thenReturn(Optional.of(dummyDevice));
            doNothing().when(outboxPublisher).publish(anyString(), anyString(), anyString(), any(), anyString(), any(), any());

            // When
            final IssueManualControlUseCase.IssueManualControlResult result =
                    sut.issue(new IssueManualControlCommand("TURTLE-001", 0.5, -0.3));

            // Then
            assertThat(result.status()).isEqualTo("ACCEPTED");
            assertThat(result.commandId()).isNotBlank();
            verify(outboxPublisher).publish(anyString(), anyString(), anyString(), any(), anyString(), any(), any());
        }

        @Test
        @DisplayName("Happy: linear_x=0.0, angular_z=0.0 정지 명령도 정상 발행한다")
        void happy_zeroSpeeds_publishedSuccessfully() {
            // Given
            when(robotDeviceRepository.findByRobotCode("TURTLE-001"))
                    .thenReturn(Optional.of(dummyDevice));
            doNothing().when(outboxPublisher).publish(anyString(), anyString(), anyString(), any(), anyString(), any(), any());

            // When
            final IssueManualControlUseCase.IssueManualControlResult result =
                    sut.issue(new IssueManualControlCommand("TURTLE-001", 0.0, 0.0));

            // Then
            assertThat(result.status()).isEqualTo("ACCEPTED");
            verify(outboxPublisher).publish(anyString(), anyString(), anyString(), any(), anyString(), any(), any());
        }

        @Test
        @DisplayName("Happy: 최대 속도값(1.0, -1.0) 경계에서도 정상 발행한다")
        void happy_maxBoundaryValues_publishedSuccessfully() {
            // Given
            when(robotDeviceRepository.findByRobotCode("TURTLE-001"))
                    .thenReturn(Optional.of(dummyDevice));
            doNothing().when(outboxPublisher).publish(anyString(), anyString(), anyString(), any(), anyString(), any(), any());

            // When
            final IssueManualControlUseCase.IssueManualControlResult result =
                    sut.issue(new IssueManualControlCommand("TURTLE-001", 1.0, -1.0));

            // Then
            assertThat(result.status()).isEqualTo("ACCEPTED");
        }

        @Test
        @DisplayName("Edge: 발행된 commandId 는 매번 고유한 UUID 이다")
        void edge_commandIdIsUniqueEachCall() {
            // Given
            when(robotDeviceRepository.findByRobotCode("TURTLE-001"))
                    .thenReturn(Optional.of(dummyDevice));
            doNothing().when(outboxPublisher).publish(anyString(), anyString(), anyString(), any(), anyString(), any(), any());

            // When
            final IssueManualControlUseCase.IssueManualControlResult result1 =
                    sut.issue(new IssueManualControlCommand("TURTLE-001", 0.1, 0.1));
            final IssueManualControlUseCase.IssueManualControlResult result2 =
                    sut.issue(new IssueManualControlCommand("TURTLE-001", 0.2, 0.2));

            // Then
            assertThat(result1.commandId()).isNotEqualTo(result2.commandId());
        }

        @Test
        @DisplayName("Edge: linear_x 최솟값(-1.0) 경계 발행 성공")
        void edge_minBoundaryLinearX_publishedSuccessfully() {
            // Given
            when(robotDeviceRepository.findByRobotCode("TURTLE-001"))
                    .thenReturn(Optional.of(dummyDevice));
            doNothing().when(outboxPublisher).publish(anyString(), anyString(), anyString(), any(), anyString(), any(), any());

            // When
            final IssueManualControlUseCase.IssueManualControlResult result =
                    sut.issue(new IssueManualControlCommand("TURTLE-001", -1.0, 0.0));

            // Then
            assertThat(result.status()).isEqualTo("ACCEPTED");
        }

        @Test
        @DisplayName("Negative: 존재하지 않는 robotId 로 요청 시 DEVICE_NOT_FOUND 예외를 던진다")
        void negative_unknownRobotId_throwsDeviceNotFound() {
            // Given
            when(robotDeviceRepository.findByRobotCode("UNKNOWN"))
                    .thenReturn(Optional.empty());

            // When & Then
            assertThatThrownBy(() -> sut.issue(new IssueManualControlCommand("UNKNOWN", 0.5, 0.5)))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(RobotDeviceErrorCode.DEVICE_NOT_FOUND));
            verify(outboxPublisher, never()).publish(anyString(), anyString(), anyString(), any(), anyString(), any(), any());
        }

        @Test
        @DisplayName("Negative: linear_x 가 1.0 초과 시 INVALID_SPEED_VALUE 예외를 던진다")
        void negative_linearXExceedsMax_throwsInvalidSpeedValue() {
            // When & Then
            assertThatThrownBy(() -> sut.issue(new IssueManualControlCommand("TURTLE-001", 1.1, 0.0)))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(RobotDeviceErrorCode.INVALID_SPEED_VALUE));
            verify(outboxPublisher, never()).publish(anyString(), anyString(), anyString(), any(), anyString(), any(), any());
        }

        @Test
        @DisplayName("Negative: angular_z 가 -1.0 미만 시 INVALID_SPEED_VALUE 예외를 던진다")
        void negative_angularZBelowMin_throwsInvalidSpeedValue() {
            // When & Then
            assertThatThrownBy(() -> sut.issue(new IssueManualControlCommand("TURTLE-001", 0.0, -1.1)))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(RobotDeviceErrorCode.INVALID_SPEED_VALUE));
            verify(outboxPublisher, never()).publish(anyString(), anyString(), anyString(), any(), anyString(), any(), any());
        }

        @Test
        @DisplayName("Negative: linear_x 가 NaN 이면 INVALID_SPEED_VALUE 예외를 던진다")
        void negative_linearXNaN_throwsInvalidSpeedValue() {
            // When & Then
            assertThatThrownBy(() -> sut.issue(new IssueManualControlCommand("TURTLE-001", Double.NaN, 0.0)))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(RobotDeviceErrorCode.INVALID_SPEED_VALUE));
        }

        @Test
        @DisplayName("Negative: command 가 null 이면 IllegalArgumentException 을 던진다")
        void negative_nullCommand_throwsIllegalArgumentException() {
            // When & Then
            assertThatThrownBy(() -> sut.issue(null))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("Negative: robotId 가 공백이면 IllegalArgumentException 을 던진다")
        void negative_blankRobotId_throwsIllegalArgumentException() {
            // When & Then
            assertThatThrownBy(() -> sut.issue(new IssueManualControlCommand("  ", 0.5, 0.5)))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }
}
