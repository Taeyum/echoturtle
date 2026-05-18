package kr.echoturtle.home.infrastructure.engagement;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.UUID;

/**
 * RestClient 기반 {@link ParticipantsCountClient} 구현체.
 *
 * <p>engagement-service {@code GET /api/v1/raids/{raidId}/participants-count} 를 동기 호출하여
 * 레이드 활성 참여자 수를 조회한다.</p>
 *
 * <p>Resilience4j {@code @CircuitBreaker} 로 장애를 격리한다.
 * 장애 시 {@link #fallbackCount(UUID, Throwable)} 가 호출되어 {@code 0}을 반환한다.</p>
 *
 * @since 2026-05-18
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RestClientParticipantsCountClient implements ParticipantsCountClient {

    private final RestClient engagementRestClient;

    /**
     * {@inheritDoc}
     *
     * <p>CircuitBreaker {@code engagement-participants-count} 가 오픈된 경우 즉시 fallback(0)을 반환한다.</p>
     */
    @Override
    @CircuitBreaker(name = "engagement-participants-count", fallbackMethod = "fallbackCount")
    @Retry(name = "engagement-participants-count")
    public long countParticipants(final UUID raidId) {
        final ParticipantsCountResponse response = this.engagementRestClient.get()
                .uri("/api/v1/raids/{raidId}/participants-count", raidId)
                .retrieve()
                .body(ParticipantsCountResponse.class);
        if (response == null) {
            log.warn("engagement-service participants-count 응답 body 가 null 입니다. raidId={}", raidId);
            return 0L;
        }
        return response.count();
    }

    /**
     * engagement-service 장애 시 참여자 수 기본값(0)을 반환한다.
     *
     * @param raidId 레이드 UUID
     * @param t      장애 원인
     * @return 기본값 {@code 0}
     * @since 2026-05-18
     */
    protected long fallbackCount(final UUID raidId, final Throwable t) {
        log.warn("engagement-service participants-count fallback 발동. raidId={}, reason={}", raidId, t.getMessage());
        return 0L;
    }
}
