package kr.echoturtle.monolithicapp.engagement.api;

import kr.echoturtle.monolithicapp.engagement.application.RankingService;
import kr.echoturtle.monolithicapp.engagement.dto.WeeklyRankingResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/**
 * 주간 랭킹 REST 컨트롤러 — 인증 불필요(공개 엔드포인트).
 *
 * <p>SecurityConfig에서 {@code /api/v1/rankings/weekly}는 {@code permitAll}로 선언되어 있다.</p>
 *
 * @since 2026-04-23
 */
@RestController
@RequestMapping("/api/v1/rankings")
@RequiredArgsConstructor
public class RankingController {

    private final RankingService rankingService;

    /**
     * 주간 랭킹 스냅샷을 조회한다.
     *
     * <p>{@code weekStart}가 없으면 이번 주 월요일(KST 기준)을 기본값으로 사용한다.
     * {@code size}는 최대 100명으로 제한된다.</p>
     *
     * @param weekStart 주간 시작일 (ISO DATE: yyyy-MM-dd, 생략 시 이번 주 월요일)
     * @param size      조회할 상위 인원 수 (기본값 20, 최대 100)
     * @return 주간 랭킹 응답 DTO
     * @since 2026-04-23
     */
    @GetMapping("/weekly")
    public WeeklyRankingResponse weekly(
            @RequestParam(value = "weekStart", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) final LocalDate weekStart,
            @RequestParam(value = "size", defaultValue = "20") final int size) {
        return this.rankingService.getWeekly(weekStart, Math.min(size, 100));
    }
}
