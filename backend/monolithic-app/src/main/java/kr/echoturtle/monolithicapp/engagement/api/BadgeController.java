package kr.echoturtle.monolithicapp.engagement.api;

import kr.echoturtle.monolithicapp.engagement.application.BadgeService;
import kr.echoturtle.monolithicapp.engagement.dto.BadgeResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 뱃지 마스터 REST 컨트롤러 — 인증 불필요(공개 엔드포인트).
 *
 * <p>SecurityConfig에서 {@code /api/v1/badges}는 {@code permitAll}로 선언되어 있다.
 * 인증된 사용자의 뱃지 보유 여부는 {@link TurtleController}의 {@code /turtles/me/badges}를 사용한다.</p>
 *
 * @since 2026-04-23
 */
@RestController
@RequestMapping("/api/v1/badges")
@RequiredArgsConstructor
public class BadgeController {

    private final BadgeService badgeService;

    /**
     * 전체 뱃지 마스터 목록을 포인트 임계값 오름차순으로 조회한다.
     *
     * <p>보유 여부 없이 마스터 데이터만 반환한다({@code owned=false, awardedAt=null}).</p>
     *
     * @return 뱃지 응답 DTO 목록
     * @since 2026-04-23
     */
    @GetMapping
    public List<BadgeResponse> list() {
        return this.badgeService.getAll();
    }
}
