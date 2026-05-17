package kr.echoturtle.home.infrastructure.robotcollection;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * RestClient 기반 {@link CumulativeOfficialCountClient} 구현체.
 *
 * <p>robot-collection-service {@code GET /api/v1/collections/cumulative/official-count} 를 동기 호출하여
 * OFFICIAL 레이드 누적 수거 건수를 조회한다.</p>
 *
 * <p>Resilience4j {@code @CircuitBreaker} 로 장애를 격리한다.
 * timeout/5xx/서킷 오픈 발생 시 {@link #fallbackCount(Throwable)} 가 호출되어 {@code 0}을 반환한다.
 * {@code @Retry} 는 fallbackMethod 없이 선언하여 retry 소진 후 CB 로 예외를 전파한다.</p>
 *
 * @since 2026-05-17
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RestClientCumulativeOfficialCountClient implements CumulativeOfficialCountClient {

    private final RestClient robotCollectionRestClient;

    /**
     * {@inheritDoc}
     *
     * <p>CircuitBreaker {@code robot-collection-cumulative} 가 오픈된 경우 즉시 fallback({@code 0})을 반환한다.
     * {@code @Retry} 는 fallbackMethod 없이 선언하여 retry 소진 후 CB 로 예외를 전파한다.</p>
     */
    @Override
    @CircuitBreaker(name = "robot-collection-cumulative", fallbackMethod = "fallbackCount")
    @Retry(name = "robot-collection-cumulative")
    public long count() {
        final CumulativeOfficialCountResponse response = this.robotCollectionRestClient.get()
                .uri("/api/v1/collections/cumulative/official-count")
                .retrieve()
                .body(CumulativeOfficialCountResponse.class);
        if (response == null) {
            log.warn("robot-collection-service cumulative/official-count 응답 body 가 null 입니다.");
            return 0L;
        }
        return response.officialCollectedCount();
    }

    /**
     * robot-collection-service 장애 시 누적 수거 건수 기본값(0)을 반환한다.
     *
     * @param t 장애 원인
     * @return 기본값 {@code 0}
     */
    protected long fallbackCount(final Throwable t) {
        log.warn("robot-collection-service cumulative fallback 발동. reason={}", t.getMessage());
        return 0L;
    }
}
