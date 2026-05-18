package kr.echoturtle.home.infrastructure.engagement;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.util.Optional;

/**
 * RestClient 기반 {@link ActiveRaidClient} 구현체.
 *
 * <p>engagement-service {@code GET /api/v1/raids/active?type=OFFICIAL} 을 동기 호출하여
 * 활성 공식 레이드 단건을 조회한다.</p>
 *
 * <p>Resilience4j {@code @CircuitBreaker} 로 장애를 격리한다.
 * 204 No Content (활성 레이드 없음) 는 fallback 없이 정상 응답으로 처리하여 {@link Optional#empty()} 를 반환한다.
 * timeout/5xx/서킷 오픈 발생 시 {@link #fallbackActiveRaid(Throwable)} 가 호출되어 empty 를 반환한다.</p>
 *
 * @since 2026-05-18
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RestClientActiveRaidClient implements ActiveRaidClient {

    private final RestClient engagementRestClient;

    /**
     * {@inheritDoc}
     *
     * <p>204 No Content 는 활성 레이드 없음을 의미하며 {@link Optional#empty()} 로 처리한다.
     * CircuitBreaker {@code engagement-active-raid} 가 오픈된 경우 즉시 fallback(empty)을 반환한다.</p>
     */
    @Override
    @CircuitBreaker(name = "engagement-active-raid", fallbackMethod = "fallbackActiveRaid")
    @Retry(name = "engagement-active-raid")
    public Optional<ActiveRaidResponse> findActiveOfficialRaid() {
        try {
            final ActiveRaidResponse response = this.engagementRestClient.get()
                    .uri("/api/v1/raids/active?type=OFFICIAL")
                    .retrieve()
                    .body(ActiveRaidResponse.class);
            return Optional.ofNullable(response);
        } catch (final HttpClientErrorException e) {
            if (e.getStatusCode() == HttpStatus.NO_CONTENT) {
                return Optional.empty();
            }
            throw e;
        }
    }

    /**
     * engagement-service 장애 시 활성 레이드 없음({@link Optional#empty()})을 반환한다.
     *
     * @param t 장애 원인
     * @return 빈 Optional
     * @since 2026-05-18
     */
    protected Optional<ActiveRaidResponse> fallbackActiveRaid(final Throwable t) {
        log.warn("engagement-service active-raid fallback 발동. reason={}", t.getMessage());
        return Optional.empty();
    }
}
