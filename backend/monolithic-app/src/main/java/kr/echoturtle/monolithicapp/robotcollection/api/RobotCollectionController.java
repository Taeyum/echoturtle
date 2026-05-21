package kr.echoturtle.monolithicapp.robotcollection.api;

import kr.echoturtle.monolithicapp.robotcollection.application.CollectionStatsService;
import kr.echoturtle.monolithicapp.robotcollection.dto.TodayStatsResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 수거 이벤트 통계 REST API 컨트롤러.
 *
 * @since 2026-04-23
 */
@RestController
@RequestMapping("/api/v1/robot-collections")
@RequiredArgsConstructor
public class RobotCollectionController {

    private final CollectionStatsService service;

    /**
     * KST 자정 기준 오늘의 수거 통계를 조회한다.
     *
     * @return 오늘 수거 통계 응답
     * @since 2026-04-23
     */
    @GetMapping("/today-stats")
    public TodayStatsResponse todayStats() {
        return this.service.today();
    }
}
