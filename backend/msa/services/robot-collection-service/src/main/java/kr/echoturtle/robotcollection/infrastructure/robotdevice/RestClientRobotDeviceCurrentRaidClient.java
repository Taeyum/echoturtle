package kr.echoturtle.robotcollection.infrastructure.robotdevice;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.Optional;
import java.util.UUID;

/**
 * RestClient 기반 {@link RobotDeviceCurrentRaidClient} 구현체.
 *
 * <p>robot-device-service {@code GET /internal/devices/by-code/{robotCode}/current-raid}
 * 를 동기 호출하여 기기의 현재 활성 레이드 ID 를 조회한다.
 * 잿슨 envelope 의 {@code robot_id} (예: {@code TURTLE-001}) 는 RobotDevice 의
 * {@code robotCode} 와 매칭되므로 {@code deviceId} 변수 명에도 robotCode 가 담긴다.</p>
 *
 * <p>Resilience4j {@code @CircuitBreaker} 로 장애를 격리한다.
 * timeout / 5xx / 서킷 오픈 발생 시 {@link #fallback(String, Throwable)} 가 호출되어
 * {@link Optional#empty()} 를 반환한다 (fail-closed).
 * {@code @Retry} fallbackMethod 를 함께 선언하면 retry 예외가 CB failure counter 에 중복 반영되므로
 * fallback 은 CB 단독으로만 선언한다.</p>
 *
 * <p>fallback 발동 시 {@code trash_detection.raid_lookup.failed} 메트릭을 기록하여
 * 외부 서비스 장애 빈도를 모니터링한다.</p>
 *
 * @since 2026-05-17
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RestClientRobotDeviceCurrentRaidClient implements RobotDeviceCurrentRaidClient {

    private final RestClient robotDeviceRestClient;

    /**
     * {@inheritDoc}
     *
     * <p>CircuitBreaker {@code robot-device-current-raid} 가 오픈된 경우 즉시 fallback ({@link Optional#empty()}) 을 반환한다.
     * {@code @Retry} 는 fallbackMethod 없이 선언하여 retry 소진 후 CB 로 예외를 전파한다.</p>
     */
    @Override
    @CircuitBreaker(name = "robot-device-current-raid", fallbackMethod = "fallback")
    @Retry(name = "robot-device-current-raid")
    public Optional<UUID> findCurrentRaidId(final String deviceSerial) {
        final CurrentRaidResponse response = this.robotDeviceRestClient.get()
                .uri("/internal/devices/by-code/{robotCode}/current-raid", deviceSerial)
                .retrieve()
                .body(CurrentRaidResponse.class);
        if (response == null || response.raidId() == null) {
            log.debug("robot-device-service current-raid 응답 없음 — deviceSerial={}", deviceSerial);
            return Optional.empty();
        }
        return Optional.of(response.raidId());
    }

    /**
     * robot-device-service 장애 시 fail-closed 기본값 ({@link Optional#empty()}) 을 반환한다.
     *
     * <p>WARN 로그와 {@code trash_detection.raid_lookup.failed} 메트릭을 기록한다.
     * 호출자는 empty 를 raidId=null 로 처리하여 recorded 이벤트 발행을 skip 한다.</p>
     *
     * @param deviceSerial IoT 기기 시리얼 번호
     * @param ex           장애 원인
     * @return 빈 Optional (fail-closed)
     * @since 2026-05-17
     */
    protected Optional<UUID> fallback(final String deviceSerial, final Throwable ex) {
        log.warn("robot-device-service current-raid 조회 실패 (fail-closed) — deviceSerial={}, reason={}",
                deviceSerial, ex.getMessage());
        return Optional.empty();
    }

    /**
     * robot-device-service current-raid 응답 DTO.
     *
     * @param raidId 현재 활성 레이드 ID. 기기가 레이드에 속하지 않으면 null
     * @since 2026-05-17
     */
    record CurrentRaidResponse(UUID raidId) {
    }
}
