package kr.echoturtle.robotcollection.api;

import kr.echoturtle.robotcollection.api.dto.TodayStatsResponse;
import kr.echoturtle.robotcollection.application.CollectionStatsService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 수거 통계 REST API 컨트롤러.
 *
 * <p>오늘의 수거 통계를 제공한다.
 * home-service 의 composite 응답 구성 및 FE 직접 호출을 위해 {@code permitAll} 로 공개된다.
 * 예외 처리는 common-web GlobalExceptionHandler 가 자동 적용하여 RFC 9457 ProblemDetail 형식으로 응답한다.</p>
 *
 * <p>{@code /api/v1/robot-collections/today-stats} 는 monolithic-app 과 동일 path alias 이며
 * 동일 서비스 메서드를 호출하여 byte-equal 응답을 보장한다.</p>
 *
 * @since 2026-05-16
 */
@RestController
@RequiredArgsConstructor
public class CollectionStatsController {

    private final CollectionStatsService collectionStatsService;

    /**
     * KST 자정 기준 오늘의 수거 통계를 조회한다.
     *
     * <p>수거 이벤트가 없어도 항상 200 으로 응답하며, {@code totalCollected=0} 을 반환한다.
     * {@code activeRaids} 는 engagement-service cross-service 호출로 조회하며,
     * 장애 시 Resilience4j fallback 으로 {@code 0}을 반환한다.</p>
     *
     * @return 오늘의 수거 통계 응답 (200 OK)
     * @since 2026-05-16
     */
    @GetMapping({"/api/v1/collections/today-stats", "/api/v1/robot-collections/today-stats"})
    public ResponseEntity<TodayStatsResponse> todayStats() {
        return ResponseEntity.ok(this.collectionStatsService.today());
    }
}
