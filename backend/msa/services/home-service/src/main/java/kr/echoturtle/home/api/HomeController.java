package kr.echoturtle.home.api;

import kr.echoturtle.home.application.HomeActiveService;
import kr.echoturtle.home.dto.HomeActiveResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 홈 화면 composite API 컨트롤러.
 *
 * <p>Gateway 를 통해 인증된 사용자에게만 노출된다.
 * X-User-Id trusted header 가 있어야 인증 통과이며, 없으면 401 을 반환한다.</p>
 *
 * @since 2026-05-18
 */
@RestController
@RequestMapping("/api/v1/home")
@RequiredArgsConstructor
public class HomeController {

    private final HomeActiveService homeActiveService;

    /**
     * 홈 활성 화면 composite 응답을 조회한다.
     *
     * <p>engagement-service, robot-collection-service, robot-device-service 에서
     * 데이터를 수집하여 단일 응답으로 조합한다.
     * 개별 downstream 장애 시 해당 필드만 기본값으로 채우며 응답 자체는 항상 200 을 반환한다.</p>
     *
     * @return 홈 활성 화면 composite 응답 (200 OK)
     * @since 2026-05-18
     */
    @GetMapping("/active")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<HomeActiveResponse> getHomeActive() {
        return ResponseEntity.ok(this.homeActiveService.getActiveComposite());
    }
}
