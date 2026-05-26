package kr.echoturtle.monolithicapp.robotdevice.api;

import java.util.UUID;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.robotdevice.application.RobotDeviceAdminService;
import kr.echoturtle.monolithicapp.robotdevice.error.RobotDeviceErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 관리자 robot-raid 할당 REST 컨트롤러.
 *
 * <p>슈퍼어드민이 OFFICIAL 레이드 활성 중 특정 robot 의 {@code currentRaidId} 를 명시
 * 할당한다. 할당 후 그 robot 이 publish 하는 {@code trash_detected} envelope 은
 * {@code ReceiveTrashDetectionService} 가 {@code CurrentRaidLookupAdapter} 를 통해
 * raid_id 를 보강하여 MongoDB 에 저장하므로, FE 가 해당 raid 의 라이브 통계에 자동
 * 표시된다.</p>
 *
 * <p>MSA {@code robot-device-service} 의 동일 API 와 시그니처를 일치시킨다.
 * 단 권한은 모놀의 어드민 컨벤션에 따라 {@code SUPER_ADMIN} 단독으로 제한한다.</p>
 *
 * @since 2026-05-26
 */
@RestController
@RequestMapping("/api/v1/admin/robots")
@PreAuthorize("hasRole('SUPER_ADMIN')")
@RequiredArgsConstructor
public class AdminRobotRaidAssignmentController {

    private final RobotDeviceAdminService robotDeviceAdminService;

    /**
     * 지정한 robot 의 currentRaidId 를 주어진 raidId 로 갱신한다.
     *
     * <p>{@code robotCode} 로 robot 을 조회한다. robot 미존재 시 404
     * ({@link RobotDeviceErrorCode#DEVICE_NOT_FOUND}).</p>
     *
     * <p>요청 body 는 없다. 재할당은 새로운 raidId 로 본 endpoint 를 다시 호출하여 덮어쓴다.</p>
     *
     * @param robotId 대상 robot 의 robotCode (예: {@code TURTLE-001})
     * @param raidId  할당할 raid ID
     * @return 204 No Content
     * @throws BusinessException robot 미존재 시
     */
    @PostMapping("/{robotId}/assign-raid/{raidId}")
    public ResponseEntity<Void> assignRaid(
            @PathVariable final String robotId,
            @PathVariable final UUID raidId) {
        this.robotDeviceAdminService.assignRaid(robotId, raidId);
        return ResponseEntity.noContent().build();
    }
}
