package kr.echoturtle.monolithicapp.home.api;

import kr.echoturtle.monolithicapp.home.application.HomeActiveService;
import kr.echoturtle.monolithicapp.home.dto.HomeActiveResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 홈 활성 화면 composite API 컨트롤러.
 *
 * <p>V1({@code /api/v1/home/active})이 정식 엔드포인트이며,
 * V2({@code /api/v2/home/active})는 deprecated 상태로 Sunset 이후 제거된다.</p>
 *
 * @since 2026-04-25
 */
@RestController
@RequiredArgsConstructor
public class HomeControllerV2 {

    private static final String SUNSET_DATE = "Sun, 31 May 2026 00:00:00 GMT";

    private final HomeActiveService homeActiveService;

    @Value("${app.public.base-url:http://localhost:8080}")
    private String publicBaseUrl;

    /**
     * 홈 활성 화면 composite 응답을 조회한다 (정식 V1 엔드포인트).
     *
     * @return 홈 활성 화면 composite 응답
     */
    @GetMapping("/api/v1/home/active")
    public ResponseEntity<HomeActiveResponse> getHomeActiveV1() {
        return ResponseEntity.ok(this.homeActiveService.getActiveComposite());
    }

    /**
     * 홈 활성 화면 composite 응답을 조회한다 (deprecated V2 엔드포인트).
     *
     * <p>이 엔드포인트는 deprecated 상태이며 {@value SUNSET_DATE} 이후 제거된다.
     * {@code /api/v1/home/active} 로 마이그레이션할 것을 권장한다.</p>
     *
     * @return Deprecation·Sunset·Link 헤더가 포함된 홈 활성 화면 composite 응답
     * @deprecated {@code /api/v1/home/active} 를 사용한다.
     */
    @Deprecated(since = "2026-04-26", forRemoval = true)
    @GetMapping("/api/v2/home/active")
    public ResponseEntity<HomeActiveResponse> getHomeActive() {
        final String successorLink = "<" + this.publicBaseUrl + "/api/v1/home/active>; rel=\"successor-version\"";
        return ResponseEntity.ok()
                .header("Deprecation", "true")
                .header("Sunset", SUNSET_DATE)
                .header("Link", successorLink)
                .body(this.homeActiveService.getActiveComposite());
    }
}
