package kr.echoturtle.engagement.api;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import kr.echoturtle.common.security.UserPrincipal;
import kr.echoturtle.engagement.api.dto.CumulativeRankingResponse;
import kr.echoturtle.engagement.application.CumulativeRankingService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 랭킹 조회 엔드포인트를 제공한다.
 *
 * <p>누적 랭킹은 공개 API 로, 인증 없이 상위 N 명 목록을 조회할 수 있다.
 * 인증된 사용자는 자신의 랭킹 정보도 함께 받는다.</p>
 *
 * @since 2026-05-17
 */
@Validated
@RestController
@RequestMapping("/api/v1/rankings")
@RequiredArgsConstructor
public class RankingController {

    private final CumulativeRankingService cumulativeRankingService;

    /**
     * 누적 랭킹 상위 N 명 및 내 위치를 조회한다.
     *
     * <p>인증 없이 호출하면 상위 N 명 목록만 반환하며, 인증된 경우 내 랭킹도 함께 반환한다.
     * 스냅샷이 존재하지 않으면 빈 목록을 반환한다.</p>
     *
     * @param top       상위 N 명 (1~100, 기본 10)
     * @param principal 인증된 사용자 principal (비인증이면 null)
     * @return 누적 랭킹 응답
     * @since 2026-05-17
     */
    @GetMapping("/cumulative")
    public ResponseEntity<CumulativeRankingResponse.Result> getCumulativeRanking(
            @RequestParam(defaultValue = "10") @Min(1) @Max(100) final int top,
            @AuthenticationPrincipal final UserPrincipal principal) {
        final java.util.UUID userId = principal != null ? principal.userId() : null;
        final CumulativeRankingResponse.Result result =
                this.cumulativeRankingService.top(top, userId);
        return ResponseEntity.ok(result);
    }
}
