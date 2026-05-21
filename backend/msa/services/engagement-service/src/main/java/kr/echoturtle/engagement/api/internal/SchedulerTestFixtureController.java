package kr.echoturtle.engagement.api.internal;

import kr.echoturtle.engagement.application.CumulativeRankingService;
import kr.echoturtle.engagement.scheduler.RaidAutoCompletionScheduler;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.ZoneId;

/**
 * 스케줄러 수동 트리거 테스트 픽스처 컨트롤러.
 *
 * <p>{@code local} 프로파일 + {@code engagement.test-fixture.enabled=true} 조건에서만 활성화된다.
 * 운영(dev/prod) 프로파일에서는 Bean 이 생성되지 않으며 endpoint 가 노출되지 않는다.</p>
 *
 * <p><b>보안 3중 격리</b>:
 * <ol>
 *   <li>{@code @Profile("local")} — dev/prod 프로파일에서 Bean 미생성</li>
 *   <li>{@code @ConditionalOnProperty} — flag 비활성화 시 Bean 미생성</li>
 *   <li>경로 {@code /internal/test-fixture/**} — Gateway 라우트 외부이므로 외부 노출 차단</li>
 * </ol>
 * </p>
 *
 * <p>E2E 시나리오에서 {@link RaidAutoCompletionScheduler#cancelExpiredScheduledRaids()} 를
 * cron 주기(60초) 없이 즉시 트리거하기 위한 local 개발 전용 유틸리티이다.
 * ShedLock 을 우회하지 않는다 — local 환경에서는 단일 파드만 기동되므로 실질적 문제가 없다.</p>
 *
 * @since 2026-05-15
 */
@Slf4j
@RestController
@RequestMapping("/internal/test-fixture/scheduler")
@RequiredArgsConstructor
@Profile("local")
@ConditionalOnProperty(name = "engagement.test-fixture.enabled", havingValue = "true")
public class SchedulerTestFixtureController {

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");

    private final RaidAutoCompletionScheduler raidAutoCompletionScheduler;
    private final CumulativeRankingService cumulativeRankingService;

    /**
     * 만료 레이드 자동 취소 스케줄러를 즉시 실행한다.
     *
     * <p>{@link RaidAutoCompletionScheduler#cancelExpiredScheduledRaids()} 를 직접 호출하여
     * cron 주기 없이 즉시 취소 처리를 수행한다.
     * ShedLock 은 그대로 동작하며 local 환경 단일 파드에서는 lock 획득에 실패하지 않는다.</p>
     *
     * <p>E2E 시나리오에서
     * {@code SchedulerTrigger#triggerCancelExpired()} 가 이 endpoint 를 호출한다.</p>
     *
     * @return 200 OK — 취소 처리 완료 (실제 취소 건수와 무관하게 200 반환)
     * @since 2026-05-15
     */
    @PostMapping("/trigger-cancel-expired")
    public ResponseEntity<Void> triggerCancelExpired() {
        log.info("test-fixture: 만료 SCHEDULED 레이드 자동 취소 스케줄러 수동 트리거");
        this.raidAutoCompletionScheduler.cancelExpiredScheduledRaids();
        return ResponseEntity.ok().build();
    }

    /**
     * 오늘(KST) 누적 랭킹 스냅샷을 즉시 재산정한다.
     *
     * <p>{@link CumulativeRankingService#refreshDailyCumulativeSnapshot} 를 직접 호출하여
     * 10 분 주기 catch-up scheduler 대기 없이 즉시 snapshot 을 생성한다.
     * E2E 시나리오에서 turtle_stats 가 채워진 직후 ranking endpoint 응답 검증에 사용한다.</p>
     *
     * @return 200 OK — 재산정 완료 (실제 생성 건수와 무관하게 200 반환)
     * @since 2026-05-20
     */
    @PostMapping("/trigger-cumulative-ranking-snapshot")
    public ResponseEntity<Void> triggerCumulativeRankingSnapshot() {
        final LocalDate today = LocalDate.now(KST);
        log.info("test-fixture: 누적 랭킹 스냅샷 수동 트리거 — snapshotDate={}", today);
        this.cumulativeRankingService.refreshDailyCumulativeSnapshot(today);
        return ResponseEntity.ok().build();
    }
}
