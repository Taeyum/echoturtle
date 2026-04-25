package kr.echoturtle.monolithicapp.home.api;

import kr.echoturtle.monolithicapp.home.application.HomeActiveService;
import kr.echoturtle.monolithicapp.home.dto.HomeActiveResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 홈 화면 v2 composite API.
 *
 * @since 2026-04-25
 */
@RestController
@RequestMapping("/api/v2/home")
@RequiredArgsConstructor
public class HomeControllerV2 {

    private final HomeActiveService homeActiveService;

    /**
     * 홈 활성 화면 composite 응답을 조회한다.
     *
     * <p>기존 {@code /api/v1/raids/home/active}는 프론트엔드 이관 후 두 스프린트 뒤 제거 예정이다.</p>
     *
     * @return 홈 활성 화면 composite 응답
     */
    @GetMapping("/active")
    public HomeActiveResponse getHomeActive() {
        return this.homeActiveService.getActiveComposite();
    }
}
