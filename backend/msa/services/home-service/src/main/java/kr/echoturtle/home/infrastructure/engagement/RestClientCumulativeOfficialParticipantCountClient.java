package kr.echoturtle.home.infrastructure.engagement;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * RestClient 기반 {@link CumulativeOfficialParticipantCountClient} 구현체.
 *
 * <p>engagement-service {@code GET /api/v1/participations/cumulative/official-count} 를 동기 호출하여
 * OFFICIAL 레이드 누적 참여자 수를 조회한다.</p>
 *
 * <p>Resilience4j {@code @CircuitBreaker} 로 장애를 격리한다.
 * timeout/5xx/서킷 오픈 발생 시 {@link #fallbackCount(Throwable)} 가 호출되어 {@code 0}을 반환한다.
 * {@code @Retry} 는 fallbackMethod 없이 선언하여 retry 소진 후 CB 로 예외를 전파한다.</p>
 *
 * @since 2026-05-19
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RestClientCumulativeOfficialParticipantCountClient
        implements CumulativeOfficialParticipantCountClient {

    private final RestClient engagementRestClient;

    /**
     * {@inheritDoc}
     *
     * <p>CircuitBreaker {@code engagement-cumulative-participants} 가 오픈된 경우 즉시 fallback({@code 0})을 반환한다.
     * {@code @Retry} 는 fallbackMethod 없이 선언하여 retry 소진 후 CB 로 예외를 전파한다.</p>
     */
    @Override
    @CircuitBreaker(name = "engagement-cumulative-participants", fallbackMethod = "fallbackCount")
    @Retry(name = "engagement-cumulative-participants")
    public long count() {
        final CumulativeOfficialParticipantCountResponse response = this.engagementRestClient.get()
                .uri("/api/v1/participations/cumulative/official-count")
                .retrieve()
                .body(CumulativeOfficialParticipantCountResponse.class);
        if (response == null) {
            log.warn("engagement-service cumulative-participants 응답 body 가 null 입니다.");
            return 0L;
        }
        return response.officialParticipantCount();
    }

    /**
     * engagement-service 장애 시 누적 참여자 수 기본값(0)을 반환한다.
     *
     * @param t 장애 원인
     * @return 기본값 {@code 0}
     * @since 2026-05-19
     */
    protected long fallbackCount(final Throwable t) {
        log.warn("engagement-service cumulative-participants fallback 발동. reason={}", t.getMessage());
        return 0L;
    }
}
