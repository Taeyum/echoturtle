package kr.echoturtle.robotcollection.infrastructure.engagement;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import kr.echoturtle.robotcollection.infrastructure.engagement.dto.RaidActiveCountClientResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * RestClient 기반 {@link RaidActiveCountClient} 구현체.
 *
 * <p>engagement-service {@code GET /api/v1/raids/active-count?type={type}} 를 동기 호출하여
 * 활성 레이드 수를 조회한다.</p>
 *
 * <p>Resilience4j {@code @CircuitBreaker} 로 장애를 격리한다.
 * timeout/5xx/서킷 오픈 발생 시 {@link #fallbackCount(String, Throwable)} 가 호출되어 {@code 0}을 반환한다.
 * {@code @Retry} 는 fallbackMethod 없이 선언하여 retry 소진 후 CB 로 예외를 전파한다.</p>
 *
 * @since 2026-05-16
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RestClientRaidActiveCountClient implements RaidActiveCountClient {

    private final RestClient engagementRestClient;

    /**
     * {@inheritDoc}
     *
     * <p>CircuitBreaker {@code engagement-active-count} 가 오픈된 경우 즉시 fallback({@code 0})을 반환한다.
     * {@code @Retry} 는 fallbackMethod 없이 선언하여 retry 소진 후 CB 로 예외를 전파한다.</p>
     */
    @Override
    @CircuitBreaker(name = "engagement-active-count", fallbackMethod = "fallbackCount")
    @Retry(name = "engagement-active-count")
    public int countActive(final String raidType) {
        final RaidActiveCountClientResponse response = this.engagementRestClient.get()
                .uri("/api/v1/raids/active-count?type={type}", raidType)
                .retrieve()
                .body(RaidActiveCountClientResponse.class);
        if (response == null) {
            log.warn("engagement-service active-count 응답 body 가 null 입니다. raidType={}", raidType);
            return 0;
        }
        return response.count();
    }

    /**
     * engagement-service 장애 시 활성 레이드 수 기본값(0)을 반환한다.
     *
     * @param raidType 레이드 유형
     * @param t        장애 원인
     * @return 기본값 {@code 0}
     */
    protected int fallbackCount(final String raidType, final Throwable t) {
        log.warn("engagement-service active-count fallback 발동. raidType={}, reason={}",
                raidType, t.getMessage());
        return 0;
    }
}
