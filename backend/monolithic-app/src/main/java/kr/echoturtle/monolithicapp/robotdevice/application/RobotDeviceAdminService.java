package kr.echoturtle.monolithicapp.robotdevice.application;

import java.util.UUID;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.robotdevice.domain.RobotDevice;
import kr.echoturtle.monolithicapp.robotdevice.error.RobotDeviceErrorCode;
import kr.echoturtle.monolithicapp.robotdevice.infrastructure.persistence.RobotDeviceRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 관리자 권한이 필요한 로봇 디바이스 명령(Command) 서비스.
 *
 * <p>현재는 슈퍼어드민의 robot-raid 명시 할당만 처리한다.
 * 조회 전용 흐름은 {@link RobotDeviceQueryService} 에서 처리하며 본 서비스는
 * 쓰기 트랜잭션을 기본으로 한다.</p>
 *
 * <p>할당 후 그 robot 이 publish 하는 {@code trash_detected} envelope 은
 * {@code CurrentRaidLookupAdapter} 가 {@code serialNumber} 로 lookup 하여 동일 row 의
 * {@code currentRaidId} 를 가져오므로, MongoDB {@code trash_detection.raid_id} 가
 * 자동으로 채워진다. 디바이스 펌웨어에 알릴 필요 없는 서버 매핑 lookup 패턴이다.</p>
 *
 * @since 2026-05-26
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class RobotDeviceAdminService {

    private final RobotDeviceRepository robotDeviceRepository;

    /**
     * 지정한 robotCode 의 로봇에 raidId 를 할당한다.
     *
     * <p>이미 raid 가 할당된 로봇이면 새 값으로 덮어쓴다 (재할당 = 덮어쓰기).</p>
     *
     * @param robotCode 대상 로봇의 식별 코드 (예: {@code TURTLE-001})
     * @param raidId    할당할 레이드 ID (null 이면 unassign 으로 동작)
     * @throws BusinessException {@link RobotDeviceErrorCode#DEVICE_NOT_FOUND} —
     *                           robotCode 에 매칭되는 로봇이 없을 때
     */
    public void assignRaid(final String robotCode, final UUID raidId) {
        final RobotDevice robot = this.robotDeviceRepository.findByRobotCode(robotCode)
                .orElseThrow(() -> new BusinessException(
                        RobotDeviceErrorCode.DEVICE_NOT_FOUND,
                        "robot_device not found — robotCode=" + robotCode));
        robot.assignRaid(raidId);
        // dirty checking 으로 flush — save 명시 호출 불필요.
        log.info("robot raid 할당 — robotCode={}, raidId={}", robotCode, raidId);
    }
}
