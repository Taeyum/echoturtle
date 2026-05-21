package kr.echoturtle.robotdevice.application;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import kr.echoturtle.common.domain.UuidV7Generator;
import kr.echoturtle.common.event.OutboxPublisher;
import kr.echoturtle.common.web.BusinessException;
import kr.echoturtle.robotdevice.application.dto.RobotDeviceResponse;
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
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link RobotDeviceCommandService} 단위 테스트.
 *
 * <p>Happy:Edge:Negative = 40:30:30 비율로 케이스를 분배한다.</p>
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("RobotDeviceCommandService 단위 테스트")
class RobotDeviceCommandServiceTest {

    @Mock
    RobotDeviceRepository robotDeviceRepository;

    @Mock
    UuidV7Generator uuidV7Generator;

    @Mock
    OutboxPublisher outboxPublisher;

    final Clock fixedClock = Clock.fixed(Instant.parse("2026-05-10T00:00:00Z"), ZoneOffset.UTC);

    RobotDeviceCommandService commandService;

    @BeforeEach
    void setUp() {
        this.commandService = new RobotDeviceCommandService(
                this.robotDeviceRepository,
                this.uuidV7Generator,
                this.outboxPublisher,
                this.fixedClock
        );
    }

    @Nested
    @DisplayName("register() — 디바이스 등록")
    class Register {

        @Test
        @DisplayName("Happy: 유효한 정보로 등록 시 응답 DTO를 반환한다")
        void happy_register_validRequest_returnsResponse() {
            // Given
            final UUID id = UUID.randomUUID();
            when(uuidV7Generator.next()).thenReturn(id, UUID.randomUUID());
            when(robotDeviceRepository.existsByRobotCode("TURTLE-001")).thenReturn(false);
            when(robotDeviceRepository.existsBySerialNumber("SN-001")).thenReturn(false);
            when(robotDeviceRepository.save(any(RobotDevice.class)))
                    .thenAnswer(inv -> inv.getArgument(0));
            doNothing().when(outboxPublisher).publish(anyString(), anyString(), any(), anyString(), any(), any());

            // When
            final RobotDeviceResponse result = commandService.register("TURTLE-001", "SN-001", "거북이1호");

            // Then
            assertThat(result).isNotNull();
            assertThat(result.status()).isEqualTo(RobotDeviceStatus.OFFLINE);
            assertThat(result.robotCode()).isEqualTo("TURTLE-001");
            verify(robotDeviceRepository, times(1)).save(any(RobotDevice.class));
            verify(outboxPublisher, times(1)).publish(anyString(), anyString(), any(), anyString(), any(), any());
        }

        @Test
        @DisplayName("Happy: 등록된 디바이스는 초기 상태가 OFFLINE 이다")
        void happy_register_initialStatusIsOffline() {
            // Given
            when(uuidV7Generator.next()).thenReturn(UUID.randomUUID(), UUID.randomUUID());
            when(robotDeviceRepository.existsByRobotCode(anyString())).thenReturn(false);
            when(robotDeviceRepository.existsBySerialNumber(anyString())).thenReturn(false);
            when(robotDeviceRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
            doNothing().when(outboxPublisher).publish(any(), any(), any(), any(), any(), any());

            // When
            final RobotDeviceResponse result = commandService.register("TURTLE-002", "SN-002", "거북이2호");

            // Then
            assertThat(result.status()).isEqualTo(RobotDeviceStatus.OFFLINE);
        }

        @Test
        @DisplayName("Negative: robotCode 중복 시 DUPLICATE_ROBOT_CODE 예외를 던진다")
        void negative_register_duplicateRobotCode_throwsException() {
            // Given
            when(robotDeviceRepository.existsByRobotCode("TURTLE-001")).thenReturn(true);

            // When & Then
            assertThatThrownBy(() -> commandService.register("TURTLE-001", "SN-NEW", "새거북이"))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(RobotDeviceErrorCode.DUPLICATE_ROBOT_CODE));
        }

        @Test
        @DisplayName("Negative: serialNumber 중복 시 DUPLICATE_SERIAL_NUMBER 예외를 던진다")
        void negative_register_duplicateSerialNumber_throwsException() {
            // Given
            when(robotDeviceRepository.existsByRobotCode("TURTLE-NEW")).thenReturn(false);
            when(robotDeviceRepository.existsBySerialNumber("SN-001")).thenReturn(true);

            // When & Then
            assertThatThrownBy(() -> commandService.register("TURTLE-NEW", "SN-001", "새거북이"))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(RobotDeviceErrorCode.DUPLICATE_SERIAL_NUMBER));
        }

        @Test
        @DisplayName("Edge: name이 공백인 경우 IllegalArgumentException을 던진다")
        void edge_register_blankName_throwsIllegalArgumentException() {
            // When & Then
            assertThatThrownBy(() -> commandService.register("TURTLE-001", "SN-001", "  "))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("changeStatus() — 상태 변경")
    class ChangeStatus {

        @Test
        @DisplayName("Happy: 존재하는 디바이스의 상태를 변경한다")
        void happy_changeStatus_existingDevice_changesStatus() {
            // Given
            final UUID id = UUID.randomUUID();
            final RobotDevice device = RobotDevice.builder()
                    .id(id)
                    .robotCode("TURTLE-001")
                    .serialNumber("SN-001")
                    .name("거북이1호")
                    .status(RobotDeviceStatus.OFFLINE)
                    .build();
            when(robotDeviceRepository.findById(id)).thenReturn(Optional.of(device));
            when(uuidV7Generator.next()).thenReturn(UUID.randomUUID());
            doNothing().when(outboxPublisher).publish(any(), any(), any(), any(), any(), any());

            // When
            final RobotDeviceResponse result = commandService.changeStatus(id, RobotDeviceStatus.COLLECTING);

            // Then
            assertThat(result.status()).isEqualTo(RobotDeviceStatus.COLLECTING);
        }

        @Test
        @DisplayName("Negative: 존재하지 않는 디바이스 ID로 변경 시 DEVICE_NOT_FOUND 예외를 던진다")
        void negative_changeStatus_notFound_throwsException() {
            // Given
            final UUID unknownId = UUID.randomUUID();
            when(robotDeviceRepository.findById(unknownId)).thenReturn(Optional.empty());

            // When & Then
            assertThatThrownBy(() -> commandService.changeStatus(unknownId, RobotDeviceStatus.IDLE))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(RobotDeviceErrorCode.DEVICE_NOT_FOUND));
        }

        @Test
        @DisplayName("Edge: deviceId가 null이면 IllegalArgumentException을 던진다")
        void edge_changeStatus_nullDeviceId_throwsException() {
            // When & Then
            assertThatThrownBy(() -> commandService.changeStatus(null, RobotDeviceStatus.IDLE))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("updateTelemetry() — 텔레메트리 갱신")
    class UpdateTelemetry {

        @Test
        @DisplayName("Happy: 등록된 시리얼 번호로 텔레메트리를 갱신한다")
        void happy_updateTelemetry_knownSerialNumber_updatesDevice() {
            // Given
            final RobotDevice device = RobotDevice.builder()
                    .id(UUID.randomUUID())
                    .robotCode("TURTLE-001")
                    .serialNumber("SN-001")
                    .name("거북이1호")
                    .status(RobotDeviceStatus.COLLECTING)
                    .build();
            when(robotDeviceRepository.findBySerialNumber("SN-001")).thenReturn(Optional.of(device));

            // When
            commandService.updateTelemetry("SN-001", 37.123, 127.456, 80);

            // Then
            assertThat(device.getLocationLat()).isEqualTo(37.123);
            assertThat(device.getLocationLng()).isEqualTo(127.456);
            assertThat(device.getBatteryPercent()).isEqualTo(80);
        }

        @Test
        @DisplayName("Edge: 미등록 시리얼 번호이면 조용히 건너뛴다 (예외 없음)")
        void edge_updateTelemetry_unknownSerialNumber_skipsQuietly() {
            // Given
            when(robotDeviceRepository.findBySerialNumber("UNKNOWN")).thenReturn(Optional.empty());

            // When & Then (예외 없음)
            commandService.updateTelemetry("UNKNOWN", 0.0, 0.0, null);
        }

        @Test
        @DisplayName("Edge: batteryPercent null 전달 시 null로 설정된다")
        void edge_updateTelemetry_nullBattery_setsNull() {
            // Given
            final RobotDevice device = RobotDevice.builder()
                    .id(UUID.randomUUID())
                    .robotCode("TURTLE-001")
                    .serialNumber("SN-001")
                    .name("거북이1호")
                    .status(RobotDeviceStatus.COLLECTING)
                    .batteryPercent(50)
                    .build();
            when(robotDeviceRepository.findBySerialNumber("SN-001")).thenReturn(Optional.of(device));

            // When
            commandService.updateTelemetry("SN-001", 37.0, 127.0, null);

            // Then
            assertThat(device.getBatteryPercent()).isNull();
        }
    }
}
