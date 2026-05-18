package kr.echoturtle.home.infrastructure.robotdevice;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.List;
import java.util.UUID;

/**
 * RestClient 기반 {@link ActivePositionsClient} 구현체.
 *
 * <p>robot-device-service {@code GET /api/v1/robot-devices/active-positions} 를 동기 호출하여
 * 현재 활성 로봇 위치 목록을 조회한다.</p>
 *
 * <p>Resilience4j {@code @CircuitBreaker} 로 장애를 격리한다.
 * 장애 시 {@link #fallbackActivePositions(UUID, Throwable)} 가 호출되어 빈 목록을 반환한다.</p>
 *
 * @since 2026-05-18
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RestClientActivePositionsClient implements ActivePositionsClient {

    private final RestClient robotDeviceRestClient;

    /**
     * {@inheritDoc}
     *
     * <p>CircuitBreaker {@code robot-device-active-positions} 가 오픈된 경우 즉시 fallback(빈 목록)을 반환한다.</p>
     */
    @Override
    @CircuitBreaker(name = "robot-device-active-positions", fallbackMethod = "fallbackActivePositions")
    @Retry(name = "robot-device-active-positions")
    public List<ActivePositionItem> findActivePositions(final UUID raidId) {
        final String uri = raidId != null
                ? UriComponentsBuilder.fromPath("/api/v1/robot-devices/active-positions")
                        .queryParam("raidId", raidId)
                        .toUriString()
                : "/api/v1/robot-devices/active-positions";

        final ActivePositionsResponse response = this.robotDeviceRestClient.get()
                .uri(uri)
                .retrieve()
                .body(ActivePositionsResponse.class);
        if (response == null || response.robots() == null) {
            log.warn("robot-device-service active-positions 응답 body 가 null 입니다.");
            return List.of();
        }
        return response.robots();
    }

    /**
     * robot-device-service 장애 시 빈 로봇 목록을 반환한다.
     *
     * @param raidId 레이드 UUID (nullable)
     * @param t      장애 원인
     * @return 빈 목록
     * @since 2026-05-18
     */
    protected List<ActivePositionItem> fallbackActivePositions(final UUID raidId, final Throwable t) {
        log.warn("robot-device-service active-positions fallback 발동. raidId={}, reason={}", raidId, t.getMessage());
        return List.of();
    }
}
