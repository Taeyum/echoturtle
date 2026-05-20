package kr.echoturtle.robotdevice.api;

import java.util.UUID;
import kr.echoturtle.robotdevice.infrastructure.persistence.RobotDeviceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 내부 서비스 전용 robot-device 조회 컨트롤러.
 *
 * <p>cluster 내부 서비스 (robot-collection-service 등) 가 robot 의 현재 활성 raid 를
 * lookup 할 때 호출한다. trash_detection 적재 시 raid_id 보강 흐름이 대표 호출자.</p>
 *
 * <p>{@link SecurityConfig} 에서 {@code /internal/devices/**} 를 permitAll 로 노출.
 * cluster 외부 접근은 k3s NetworkPolicy + ingress (gateway) 가 차단한다 — gateway 는
 * {@code /internal/} 라우팅 정의가 없으므로 외부로 노출되지 않는다.</p>
 *
 * @since 2026-05-20
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/internal/devices")
public class InternalRobotDeviceController {

    private final RobotDeviceRepository robotDeviceRepository;

    /**
     * robot_code 로 robot 을 조회하여 현재 활성 raid ID 를 반환한다.
     *
     * <p>잿슨 envelope 의 {@code robot_id} (예: {@code TURTLE-001}) 가
     * {@link kr.echoturtle.robotdevice.domain.RobotDevice#getRobotCode()} 와 매칭된다.
     * raid 미할당 상태이면 {@code raidId=null} 응답한다.</p>
     *
     * @param robotCode robot 식별 코드 (예: {@code TURTLE-001})
     * @return 200 OK + {@link CurrentRaidResponse} (raidId 가 null 일 수 있음).
     *         robot 자체가 미존재면 404 Not Found
     */
    @GetMapping("/by-code/{robotCode}/current-raid")
    public ResponseEntity<CurrentRaidResponse> getCurrentRaidByCode(
            @PathVariable final String robotCode) {
        return this.robotDeviceRepository.findByRobotCode(robotCode)
                .map(d -> ResponseEntity.ok(new CurrentRaidResponse(d.getCurrentRaidId())))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /**
     * 현재 활성 raid 응답 DTO.
     *
     * @param raidId robot 의 현재 활성 raid ID. 미할당이면 {@code null}
     */
    public record CurrentRaidResponse(UUID raidId) {}
}
