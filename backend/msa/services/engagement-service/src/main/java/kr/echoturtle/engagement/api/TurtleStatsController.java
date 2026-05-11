package kr.echoturtle.engagement.api;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import kr.echoturtle.common.security.UserPrincipal;
import kr.echoturtle.engagement.api.dto.TurtleStatsResponse;
import kr.echoturtle.engagement.application.TurtleStatsService;
import kr.echoturtle.engagement.domain.TurtleStats;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 거북이 통계 조회 및 랭킹 조회 엔드포인트를 제공한다.
 *
 * <p>내 통계 조회는 인증 필수. 랭킹 조회는 공개 API 다.
 * limit 파라미터 범위 검증은 Bean Validation(@Min/@Max)으로 위임하며,
 * 위반 시 {@link kr.echoturtle.engagement.api.error.EngagementExceptionHandler} 가
 * ENG_004(INVALID_PARAMETER) 코드를 422 로 반환한다.</p>
 *
 * @since 2026-05-11
 */
@Validated
@RestController
@RequestMapping("/api/v1/turtle-stats")
@RequiredArgsConstructor
public class TurtleStatsController {

    private final TurtleStatsService turtleStatsService;

    /**
     * 내 거북이 통계를 조회한다 — 인증 필수.
     *
     * @param principal 인증된 사용자 principal
     * @return 내 거북이 통계 응답
     * @since 2026-05-11
     */
    @GetMapping("/me")
    @PreAuthorize("hasAnyRole('USER','ADMIN','SUPER_ADMIN')")
    public ResponseEntity<TurtleStatsResponse.Detail> getMyStats(
            @AuthenticationPrincipal final UserPrincipal principal) {
        final TurtleStats stats = this.turtleStatsService.findByUserId(principal.userId());
        return ResponseEntity.ok(TurtleStatsResponse.Detail.from(stats));
    }

    /**
     * 포인트 기준 상위 랭킹 목록을 조회한다.
     *
     * <p>limit 는 1~100 사이여야 한다. 범위를 벗어나면 422 ENG_004 를 반환한다.</p>
     *
     * @param limit 조회 상한 (1~100, 기본 10)
     * @return 랭킹 목록 응답
     * @since 2026-05-11
     */
    @GetMapping("/ranking")
    public ResponseEntity<TurtleStatsResponse.Ranking> getRanking(
            @RequestParam(defaultValue = "10") @Min(1) @Max(100) final int limit) {
        final List<TurtleStats> statsList = this.turtleStatsService.findTopByPoints(limit);
        return ResponseEntity.ok(TurtleStatsResponse.Ranking.from(statsList));
    }
}
