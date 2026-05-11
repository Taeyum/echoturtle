package kr.echoturtle.robotdevice.application;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import kr.echoturtle.common.web.BusinessException;
import kr.echoturtle.robotdevice.application.dto.RobotDeviceResponse;
import kr.echoturtle.robotdevice.domain.RobotDevice;
import kr.echoturtle.robotdevice.domain.RobotDeviceErrorCode;
import kr.echoturtle.robotdevice.domain.RobotDeviceStatus;
import kr.echoturtle.robotdevice.infrastructure.persistence.RobotDeviceRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

/**
 * {@link RobotDeviceQueryService} 단위 테스트.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("RobotDeviceQueryService 단위 테스트")
class RobotDeviceQueryServiceTest {

    @Mock
    RobotDeviceRepository robotDeviceRepository;

    @InjectMocks
    RobotDeviceQueryService queryService;

    @Nested
    @DisplayName("findById() — 단건 조회")
    class FindById {

        @Test
        @DisplayName("Happy: 존재하는 ID로 조회하면 응답 DTO를 반환한다")
        void happy_findById_exists_returnsResponse() {
            // Given
            final UUID id = UUID.randomUUID();
            final RobotDevice device = buildDevice(id, RobotDeviceStatus.IDLE);
            when(robotDeviceRepository.findById(id)).thenReturn(Optional.of(device));

            // When
            final RobotDeviceResponse result = queryService.findById(id);

            // Then
            assertThat(result.robotId()).isEqualTo(id);
            assertThat(result.status()).isEqualTo(RobotDeviceStatus.IDLE);
        }

        @Test
        @DisplayName("Negative: 존재하지 않는 ID로 조회하면 DEVICE_NOT_FOUND 예외를 던진다")
        void negative_findById_notFound_throwsException() {
            // Given
            final UUID id = UUID.randomUUID();
            when(robotDeviceRepository.findById(id)).thenReturn(Optional.empty());

            // When & Then
            assertThatThrownBy(() -> queryService.findById(id))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(RobotDeviceErrorCode.DEVICE_NOT_FOUND));
        }
    }

    @Nested
    @DisplayName("findActivePositions() — 활성 위치 조회")
    class FindActivePositions {

        @Test
        @DisplayName("Happy: raidId 없이 조회하면 COLLECTING 상태 전체 디바이스를 반환한다")
        void happy_findActivePositions_noRaidId_returnsAllCollecting() {
            // Given
            final RobotDevice d1 = buildDevice(UUID.randomUUID(), RobotDeviceStatus.COLLECTING);
            final RobotDevice d2 = buildDevice(UUID.randomUUID(), RobotDeviceStatus.COLLECTING);
            when(robotDeviceRepository.findByStatus(RobotDeviceStatus.COLLECTING)).thenReturn(List.of(d1, d2));

            // When
            final List<RobotDeviceResponse> result = queryService.findActivePositions(Optional.empty());

            // Then
            assertThat(result).hasSize(2);
            assertThat(result).allMatch(r -> r.status() == RobotDeviceStatus.COLLECTING);
        }

        @Test
        @DisplayName("Happy: raidId로 조회하면 해당 레이드의 COLLECTING 디바이스만 반환한다")
        void happy_findActivePositions_withRaidId_returnsFiltered() {
            // Given
            final UUID raidId = UUID.randomUUID();
            final RobotDevice d1 = buildDevice(UUID.randomUUID(), RobotDeviceStatus.COLLECTING);
            when(robotDeviceRepository.findByCurrentRaidIdAndStatus(raidId, RobotDeviceStatus.COLLECTING))
                    .thenReturn(List.of(d1));

            // When
            final List<RobotDeviceResponse> result = queryService.findActivePositions(Optional.of(raidId));

            // Then
            assertThat(result).hasSize(1);
        }

        @Test
        @DisplayName("Edge: 활성 디바이스가 없으면 빈 리스트를 반환한다")
        void edge_findActivePositions_noActiveDevices_returnsEmptyList() {
            // Given
            when(robotDeviceRepository.findByStatus(RobotDeviceStatus.COLLECTING)).thenReturn(List.of());

            // When
            final List<RobotDeviceResponse> result = queryService.findActivePositions(Optional.empty());

            // Then
            assertThat(result).isEmpty();
        }
    }

    private RobotDevice buildDevice(final UUID id, final RobotDeviceStatus status) {
        return RobotDevice.builder()
                .id(id)
                .robotCode("TURTLE-001")
                .serialNumber("SN-" + id)
                .name("거북이")
                .status(status)
                .build();
    }
}
