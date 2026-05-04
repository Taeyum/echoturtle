package kr.echoturtle.monolithicapp.engagement.api;

import kr.echoturtle.monolithicapp.common.security.UserPrincipal;
import kr.echoturtle.monolithicapp.engagement.application.RankingService;
import kr.echoturtle.monolithicapp.engagement.dto.CumulativeRankingResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/**
 * 누적 랭킹 REST 컨트롤러 — 인증 불필요(공개 엔드포인트).
 *
 * <p>SecurityConfig에서 {@code /api/v1/rankings/cumulative}는 {@code permitAll}로 선언되어 있다.</p>
 *
 * @since 2026-04-23
 */
@RestController
@RequestMapping("/api/v1/rankings")
@RequiredArgsConstructor
public class RankingController {

    private final RankingService rankingService;

    /**
     * 누적 랭킹 스냅샷을 조회한다.
     *
     * <p>{@code snapshotDate}가 없으면 오늘(KST 기준)을 기본값으로 사용한다.
     * {@code size}는 최대 100명으로 제한된다.</p>
     *
     * @param principal 현재 로그인 사용자 principal (없으면 null)
     * @param snapshotDate 스냅샷 기준일 (ISO DATE: yyyy-MM-dd, 생략 시 오늘)
     * @param size      조회할 상위 인원 수 (기본값 20, 최대 100)
     * @return 누적 랭킹 응답 DTO
     * @since 2026-04-23
     */
    @GetMapping("/cumulative")
    public CumulativeRankingResponse cumulative(
            @AuthenticationPrincipal final UserPrincipal principal,
            @RequestParam(value = "snapshotDate", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) final LocalDate snapshotDate,
            @RequestParam(value = "size", defaultValue = "20") final int size) {
        return this.rankingService.getCumulative(
                snapshotDate,
                Math.min(size, 100),
                principal != null ? principal.userId() : null
        );
    }
}
