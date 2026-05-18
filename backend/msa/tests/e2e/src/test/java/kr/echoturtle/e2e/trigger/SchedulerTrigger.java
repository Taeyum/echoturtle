package kr.echoturtle.e2e.trigger;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestClient;

import java.util.Map;
import java.util.Objects;

/**
 * engagement-service 스케줄러를 테스트 환경에서 강제 실행하는 trigger wrapper.
 *
 * <p>E2E 시나리오에서 만료 레이드 자동 취소 스케줄러(RaidAutoCompletionScheduler)를
 * 외부에서 트리거하기 위해 사용한다.
 * engagement-service 가 {@code local} profile 로 기동 중일 때만 동작한다.</p>
 *
 * <p><b>중요 — 후속 Issue 선결 조건</b>:
 * 현재 engagement-service 에는
 * {@code POST /internal/test-fixture/scheduler/trigger-cancel-expired} endpoint 가
 * 구현되어 있지 않다.
 * 이 endpoint 신설은 후속 Issue(Mr227ScheduledAutoCancelTest) 의 영역이다.
 * 따라서 {@link #triggerCancelExpired()} 를 호출하면
 * engagement-service 가 404 를 반환하거나 연결이 거부될 수 있다.
 * 호출 측은 반환된 {@link ResponseEntity} 의 status code 를 확인한 후 검증을 진행해야 한다.</p>
 *
 * @since 2026-05-15
 */
public class SchedulerTrigger {

    /**
     * 만료 레이드 자동 취소 스케줄러를 트리거하는 endpoint path.
     *
     * <p>engagement-service 에 이 endpoint 가 신설되기 전까지는
     * 404 응답이 정상이다.
     * endpoint 신설 후에는 ShedLock 을 우회하는 test-fixture flag 와 함께
     * {@link RaidAutoCompletionScheduler#cancelExpiredScheduledRaids} 를 직접 호출한다.</p>
     */
    public static final String TRIGGER_CANCEL_EXPIRED_PATH =
            "/internal/test-fixture/scheduler/trigger-cancel-expired";

    private final RestClient restClient;

    /**
     * engagement-service base URL 로 SchedulerTrigger 를 생성한다.
     *
     * @param engagementServiceBaseUrl engagement-service base URL (예: {@code http://localhost:8087})
     * @since 2026-05-15
     */
    public SchedulerTrigger(final String engagementServiceBaseUrl) {
        Objects.requireNonNull(engagementServiceBaseUrl, "engagementServiceBaseUrl must not be null");
        this.restClient = RestClient.builder()
                .baseUrl(engagementServiceBaseUrl)
                .defaultStatusHandler(status -> true, (request, response) -> {
                    // 에러 응답도 ResponseEntity 로 반환하도록 statusHandler 를 무력화
                })
                .build();
    }

    /**
     * 만료 레이드 자동 취소 스케줄러를 강제 실행한다.
     *
     * <p>engagement-service 의 {@code /internal/test-fixture/scheduler/trigger-cancel-expired}
     * endpoint 를 직접 호출한다.
     * 이 endpoint 는 현재 미구현 상태이며, 신설 이후에 정상 동작한다.</p>
     *
     * <p>endpoint 신설 전 대안:
     * <ul>
     *   <li>테스트에서 충분한 시간(60초 이상)을 대기하여 cron 이 자동 실행되도록 한다.</li>
     *   <li>또는 engagement-service 의 {@code application-local.yml} 에
     *       {@code scheduler.auto-cancel.cron: "* * * * * *"} (매 초 실행) 로 override 한다.</li>
     * </ul>
     * </p>
     *
     * @return HTTP 응답 entity — endpoint 미구현 시 404, 정상 시 200
     * @since 2026-05-15
     */
    public ResponseEntity<Map> triggerCancelExpired() {
        return this.restClient.post()
                .uri(TRIGGER_CANCEL_EXPIRED_PATH)
                .header(HttpHeaders.CONTENT_TYPE, "application/json")
                .retrieve()
                .toEntity(Map.class);
    }
}
