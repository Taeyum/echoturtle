package kr.echoturtle.robotdevice.api;

import java.util.UUID;
import kr.echoturtle.robotdevice.domain.RobotDevice;
import kr.echoturtle.robotdevice.domain.RobotDeviceErrorCode;
import kr.echoturtle.robotdevice.infrastructure.persistence.RobotDeviceRepository;
import kr.echoturtle.common.web.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 관리자 robot-raid 할당 REST 컨트롤러.
 *
 * <p>슈퍼어드민이 OFFICIAL 레이드 활성 중 특정 robot 의 {@code currentRaidId} 를 명시
 * 할당한다. 할당 후 그 robot 이 publish 하는 {@code trash_detected} 사진은
 * robot-collection-service 의 consumer 가 raid_id 를 보강하여 INSERT 하므로 FE 가
 * 해당 raid 의 라이브 통계에 자동 표시한다.</p>
 *
 * <p>이 endpoint 는 발표 시연용 최소 흐름이다. 영구적으로는 raid activate 시 robot
 * 할당을 engagement-service ↔ robot-device-service cross-BC 로 자동화하는 게 권장된다.</p>
 *
 * @since 2026-05-20
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/admin/robots")
public class AdminRobotRaidAssignmentController {

    private final RobotDeviceRepository robotDeviceRepository;

    /**
     * 지정한 robot 의 currentRaidId 를 주어진 raidId 로 갱신한다.
     *
     * <p>robot_code 로 robot 을 조회한다. robot 미존재 시 404 (ENG-style ErrorCode).</p>
     *
     * @param robotId 대상 robot 의 robotCode (예: {@code TURTLE-001})
     * @param raidId  할당할 raid ID
     * @return 204 No Content
     * @throws BusinessException robot 미존재 시
     */
    @PostMapping("/{robotId}/assign-raid/{raidId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN')")
    @Transactional
    public ResponseEntity<Void> assignRaid(
            @PathVariable final String robotId,
            @PathVariable final UUID raidId) {
        final RobotDevice robot = this.robotDeviceRepository.findByRobotCode(robotId)
                .orElseThrow(() -> new BusinessException(RobotDeviceErrorCode.DEVICE_NOT_FOUND));
        robot.assignRaid(raidId);
        this.robotDeviceRepository.save(robot);
        log.info("robot raid 할당 — robotId={}, raidId={}", robotId, raidId);
        return ResponseEntity.noContent().build();
    }
}
