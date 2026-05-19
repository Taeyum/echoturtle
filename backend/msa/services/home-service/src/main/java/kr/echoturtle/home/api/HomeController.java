package kr.echoturtle.home.api;

import kr.echoturtle.home.application.HomeActiveService;
import kr.echoturtle.home.dto.HomeActiveResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 홈 화면 composite API 컨트롤러.
 *
 * <p>monolithic-app parity 로 비로그인 사용자까지 허용한다.
 * 내부 호출은 user-id 를 사용하지 않으며, downstream 장애 시 fallback 으로 200 을 보장한다.</p>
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
     * 개별 downstream 장애 시 해당 필드만 기본값으로 채우며 응답 자체는 항상 200 을 반환한다.
     * 비로그인 호출도 허용되며 응답 형태는 동일하다.</p>
     *
     * @return 홈 활성 화면 composite 응답 (200 OK)
     * @since 2026-05-18
     */
    @GetMapping("/active")
    public ResponseEntity<HomeActiveResponse> getHomeActive() {
        return ResponseEntity.ok(this.homeActiveService.getActiveComposite());
    }
}
