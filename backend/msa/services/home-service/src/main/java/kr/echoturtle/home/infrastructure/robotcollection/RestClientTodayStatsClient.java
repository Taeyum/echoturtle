package kr.echoturtle.home.infrastructure.robotcollection;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * RestClient 기반 {@link TodayStatsClient} 구현체.
 *
 * <p>robot-collection-service {@code GET /api/v1/collections/today-stats} 를 동기 호출하여
 * 오늘의 총 수거 건수를 조회한다.</p>
 *
 * <p>Resilience4j {@code @CircuitBreaker} 로 장애를 격리한다.
 * 장애 시 {@link #fallbackTotalCollected(Throwable)} 가 호출되어 {@code 0}을 반환한다.</p>
 *
 * @since 2026-05-18
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RestClientTodayStatsClient implements TodayStatsClient {

    private final RestClient robotCollectionRestClient;

    /**
     * {@inheritDoc}
     *
     * <p>CircuitBreaker {@code robot-collection-today-stats} 가 오픈된 경우 즉시 fallback(0)을 반환한다.</p>
     */
    @Override
    @CircuitBreaker(name = "robot-collection-today-stats", fallbackMethod = "fallbackTotalCollected")
    @Retry(name = "robot-collection-today-stats")
    public long getTotalCollectedToday() {
        final TodayStatsResponse response = this.robotCollectionRestClient.get()
                .uri("/api/v1/collections/today-stats")
                .retrieve()
                .body(TodayStatsResponse.class);
        if (response == null || response.todayStats() == null) {
            log.warn("robot-collection-service today-stats 응답 body 가 null 입니다.");
            return 0L;
        }
        return response.todayStats().totalCollected();
    }

    /**
     * robot-collection-service 장애 시 오늘 수거 건수 기본값(0)을 반환한다.
     *
     * @param t 장애 원인
     * @return 기본값 {@code 0}
     * @since 2026-05-18
     */
    protected long fallbackTotalCollected(final Throwable t) {
        log.warn("robot-collection-service today-stats fallback 발동. reason={}", t.getMessage());
        return 0L;
    }
}
