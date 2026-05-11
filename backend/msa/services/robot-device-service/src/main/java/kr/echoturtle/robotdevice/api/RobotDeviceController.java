package kr.echoturtle.robotdevice.api;

import jakarta.validation.Valid;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import kr.echoturtle.robotdevice.application.RobotDeviceCommandService;
import kr.echoturtle.robotdevice.application.RobotDeviceQueryService;
import kr.echoturtle.robotdevice.application.dto.ChangeStatusRequest;
import kr.echoturtle.robotdevice.application.dto.RegisterRobotDeviceRequest;
import kr.echoturtle.robotdevice.application.dto.RobotDeviceListResponse;
import kr.echoturtle.robotdevice.application.dto.RobotDeviceResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * 로봇 디바이스 REST API 컨트롤러.
 *
 * <p>monolithic-app 의 {@code GET /api/v1/robot-devices/active-positions} 와 1:1 호환한다.</p>
 * <p>신규 endpoint: 디바이스 등록, 전체/단건 조회, 상태 변경.</p>
 *
 * @since 2026-05-10
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/robot-devices")
public class RobotDeviceController {

    private final RobotDeviceCommandService commandService;
    private final RobotDeviceQueryService queryService;

    /**
     * 전체 로봇 디바이스 목록을 조회한다.
     *
     * @return 200 OK + 전체 로봇 디바이스 목록
     */
    @GetMapping
    public ResponseEntity<RobotDeviceListResponse> findAll() {
        final List<RobotDeviceResponse> robots = this.queryService.findAll();
        return ResponseEntity.ok(new RobotDeviceListResponse(robots, OffsetDateTime.now()));
    }

    /**
     * UUID로 특정 로봇 디바이스를 단건 조회한다.
     *
     * @param deviceId 조회할 디바이스 UUID
     * @return 200 OK + 단건 응답
     */
    @GetMapping("/{deviceId}")
    public ResponseEntity<RobotDeviceResponse> findById(
            @PathVariable final UUID deviceId
    ) {
        return ResponseEntity.ok(this.queryService.findById(deviceId));
    }

    /**
     * 현재 활성(COLLECTING) 상태인 로봇 디바이스의 위치 목록을 조회한다.
     *
     * <p>raidId 파라미터를 전달하면 해당 레이드에 속한 로봇만 필터링하여 반환한다.</p>
     *
     * @param raidId 필터링할 레이드 ID (선택, nullable)
     * @return 200 OK + 활성 로봇 디바이스 목록
     */
    @GetMapping("/active-positions")
    public ResponseEntity<RobotDeviceListResponse> getActivePositions(
            @RequestParam(required = false) final UUID raidId
    ) {
        final List<RobotDeviceResponse> robots =
                this.queryService.findActivePositions(Optional.ofNullable(raidId));
        return ResponseEntity.ok(new RobotDeviceListResponse(robots, OffsetDateTime.now()));
    }

    /**
     * 새 로봇 디바이스를 등록한다.
     *
     * @param request 등록 요청 DTO
     * @return 201 Created + 등록된 디바이스 응답, Location 헤더 포함
     */
    @PostMapping
    public ResponseEntity<RobotDeviceResponse> register(
            @Valid @RequestBody final RegisterRobotDeviceRequest request
    ) {
        final RobotDeviceResponse response = this.commandService.register(
                request.robotCode(),
                request.serialNumber(),
                request.name()
        );
        final var location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(response.robotId())
                .toUri();
        return ResponseEntity.created(location).body(response);
    }

    /**
     * 로봇 디바이스의 운영 상태를 변경한다.
     *
     * @param deviceId 대상 디바이스 UUID
     * @param request  상태 변경 요청 DTO
     * @return 200 OK + 상태 변경된 디바이스 응답
     */
    @PatchMapping("/{deviceId}/status")
    public ResponseEntity<RobotDeviceResponse> changeStatus(
            @PathVariable final UUID deviceId,
            @Valid @RequestBody final ChangeStatusRequest request
    ) {
        return ResponseEntity.ok(this.commandService.changeStatus(deviceId, request.status()));
    }
}
