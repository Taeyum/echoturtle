package kr.echoturtle.monolithicapp.robotdevice.api;

import kr.echoturtle.monolithicapp.robotdevice.application.RobotDeviceQueryService;
import kr.echoturtle.monolithicapp.robotdevice.domain.RobotDeviceResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * 로봇 디바이스 REST API 컨트롤러.
 *
 * <p>{@code GET /active-positions} 엔드포인트는 {@code SecurityConfig}에서 permitAll로 등록되어 있다.</p>
 *
 * @since 2026-04-23
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/robot-devices")
public class RobotDeviceController {

    private final RobotDeviceQueryService robotDeviceQueryService;

    /**
     * 현재 활성(COLLECTING) 상태인 로봇 디바이스의 위치 목록을 조회한다.
     *
     * <p>raidId 파라미터를 전달하면 해당 레이드에 속한 로봇만 필터링하여 반환한다.
     * 파라미터를 생략하면 전체 활성 로봇 목록을 반환한다.</p>
     *
     * @param raidId 필터링할 레이드 ID (선택, nullable)
     * @return 200 OK + wrapper 형태의 활성 로봇 디바이스 응답
     * @since 2026-04-23
     */
    @GetMapping("/active-positions")
    public ResponseEntity<RobotDeviceListResponse> getActivePositions(
            @RequestParam(required = false) final UUID raidId
    ) {
        final List<RobotDeviceResponse> robots =
                this.robotDeviceQueryService.findActivePositions(Optional.ofNullable(raidId));
        return ResponseEntity.ok(new RobotDeviceListResponse(robots, OffsetDateTime.now()));
    }
}
