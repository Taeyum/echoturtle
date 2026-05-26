package kr.echoturtle.monolithicapp.robotdevice.application;

import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.robotdevice.domain.RobotDevice;
import kr.echoturtle.monolithicapp.robotdevice.domain.RobotDeviceStatus;
import kr.echoturtle.monolithicapp.robotdevice.error.RobotDeviceErrorCode;
import kr.echoturtle.monolithicapp.robotdevice.infrastructure.persistence.RobotDeviceRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

/**
 * {@link RobotDeviceAdminService} 단위 테스트.
 *
 * <p>repository 와 도메인 메서드 호출 흐름, 미존재 robot 의 BusinessException 변환,
 * 재할당(덮어쓰기) 시 도메인 상태 변경을 Mockito 로 검증한다.</p>
 *
 * @since 2026-05-26
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("RobotDeviceAdminService 단위 테스트")
class RobotDeviceAdminServiceTest {

    @Mock
    private RobotDeviceRepository robotDeviceRepository;

    @InjectMocks
    private RobotDeviceAdminService robotDeviceAdminService;

    private static RobotDevice newRobot(final UUID currentRaidId) {
        return RobotDevice.builder()
                .id(UUID.fromString("30000000-0000-0000-0000-000000000001"))
                .robotCode("TURTLE-001")
                .serialNumber("turtle_small_001")
                .name("거북이-01")
                .status(RobotDeviceStatus.IDLE)
                .batteryPercent(90)
                .locationLat(35.1491)
                .locationLng(126.9202)
                .currentRaidId(currentRaidId)
                .build();
    }

    @Test
    @DisplayName("정상 robotCode + raidId 면 도메인의 currentRaidId 가 갱신되고 save 명시 호출 불필요")
    void assignRaid_success_updatesDomainAndRelyOnDirtyChecking() {
        // Given
        final RobotDevice robot = newRobot(null);
        final UUID raidId = UUID.fromString("40000000-0000-0000-0000-000000000001");
        given(this.robotDeviceRepository.findByRobotCode("TURTLE-001")).willReturn(Optional.of(robot));

        // When
        this.robotDeviceAdminService.assignRaid("TURTLE-001", raidId);

        // Then
        assertThat(robot.getCurrentRaidId()).isEqualTo(raidId);
        then(this.robotDeviceRepository).should(never()).save(robot);
    }

    @Test
    @DisplayName("미존재 robotCode 면 BusinessException(RDE_001) 발생")
    void assignRaid_robotNotFound_throwsBusinessException() {
        // Given
        final UUID raidId = UUID.fromString("40000000-0000-0000-0000-000000000002");
        given(this.robotDeviceRepository.findByRobotCode("MISSING")).willReturn(Optional.empty());

        // When / Then
        assertThatThrownBy(() -> this.robotDeviceAdminService.assignRaid("MISSING", raidId))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getErrorCode())
                .isEqualTo(RobotDeviceErrorCode.DEVICE_NOT_FOUND);
    }

    @Test
    @DisplayName("이미 raid 가 할당된 robot 도 새 raidId 로 덮어쓰기")
    void assignRaid_overwritesExistingRaid() {
        // Given
        final UUID oldRaidId = UUID.fromString("40000000-0000-0000-0000-000000000003");
        final UUID newRaidId = UUID.fromString("40000000-0000-0000-0000-000000000004");
        final RobotDevice robot = newRobot(oldRaidId);
        given(this.robotDeviceRepository.findByRobotCode("TURTLE-001")).willReturn(Optional.of(robot));

        // When
        this.robotDeviceAdminService.assignRaid("TURTLE-001", newRaidId);

        // Then
        assertThat(robot.getCurrentRaidId()).isEqualTo(newRaidId);
    }
}
