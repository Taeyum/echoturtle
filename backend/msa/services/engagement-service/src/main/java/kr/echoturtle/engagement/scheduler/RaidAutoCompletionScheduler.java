package kr.echoturtle.engagement.scheduler;

import kr.echoturtle.engagement.application.RaidAutoCompletionService;
import kr.echoturtle.engagement.domain.RaidStatus;
import kr.echoturtle.engagement.infrastructure.persistence.RaidRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 만료된 레이드를 자동 취소하는 스케줄러.
 *
 * <p>매 분 0초에 실행되며, ShedLock({@code @SchedulerLock}) 으로 k3s 멀티 파드 환경에서
 * 단일 파드만 실행됨을 보장한다.</p>
 *
 * <p><b>chunk 처리 전략</b>:
 * <ul>
 *   <li>한 run 당 최대 {@value #MAX_RAIDS_PER_RUN} 건까지 처리 (run cap)</li>
 *   <li>{@value #CHUNK_SIZE} 건씩 DB 조회하여 처리 (chunk size)</li>
 *   <li>같은 run 에서 이미 시도한 raidId 는 {@code attemptedRaidIds} Set 으로 dedup</li>
 *   <li>개별 레이드 처리 실패는 WARN 로그만 남기고 다음 레이드를 계속 처리</li>
 * </ul>
 * </p>
 *
 * <p><b>ShedLock 설정</b>:
 * <ul>
 *   <li>{@code lockAtMostFor = "PT50S"}: cron 주기(60초)보다 짧게 설정하여 비정상 종료 시 다음 주기 전 자동 해제</li>
 *   <li>{@code lockAtLeastFor = "PT5S"}: 빠른 완료 후 즉시 재실행(duplicate run) 방지</li>
 * </ul>
 * </p>
 *
 * @since 2026-05-11
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RaidAutoCompletionScheduler {

    private static final int CHUNK_SIZE = 100;
    private static final int MAX_RAIDS_PER_RUN = 500;

    private final RaidRepository raidRepository;
    private final RaidAutoCompletionService raidAutoCompletionService;
    private final Clock systemClock;

    /**
     * 만료된 SCHEDULED 레이드를 자동 취소 처리한다 — 매 분 0초.
     *
     * <p>endAt 이 현재 시각보다 이전인 SCHEDULED 레이드를 chunk 단위로 조회하여
     * {@link RaidAutoCompletionService#cancelExpiredScheduledRaid} 를 호출한다.</p>
     *
     * @since 2026-05-11
     */
    @SchedulerLock(
            name = "engagement.raid-auto-cancel-expired-scheduled",
            lockAtMostFor = "PT50S",
            lockAtLeastFor = "PT5S"
    )
    @Scheduled(cron = "0 * * * * *", zone = "Asia/Seoul")
    public void cancelExpiredScheduledRaids() {
        this.runCappedCancelChunks();
    }

    /**
     * 만료된 ACTIVE 레이드를 자동 완료 처리한다 — 매 분 0초.
     *
     * <p>endAt 이 현재 시각보다 이전인 ACTIVE 레이드를 chunk 단위로 조회하여
     * {@link RaidAutoCompletionService#completeExpiredActiveRaid} 를 호출한다.
     * 완료 처리 자체는 raid 트랜잭션 안에서 끝나며, 후속 주최자 보너스 정산은
     * {@code RewardSettlementService} 가 AFTER_COMMIT Spring listener 로 수신한다.</p>
     *
     * <p>{@link #cancelExpiredScheduledRaids} 와 별도 lock 이름을 사용하여 두 cron 이
     * 같은 분에 병렬로 동작할 수 있게 한다 (각 cron 의 처리 대상 status 가 서로 겹치지 않음).</p>
     *
     * @since 2026-05-20
     */
    @SchedulerLock(
            name = "engagement.raid-auto-completion",
            lockAtMostFor = "PT50S",
            lockAtLeastFor = "PT5S"
    )
    @Scheduled(cron = "0 * * * * *", zone = "Asia/Seoul")
    public void completeExpiredActiveRaids() {
        this.runCappedCompletionChunks();
    }

    private void runCappedCancelChunks() {
        long totalCancelled = 0L;
        int attempted = 0;
        final Set<UUID> attemptedRaidIds = new HashSet<>();

        while (attempted < MAX_RAIDS_PER_RUN) {
            final int pageSize = Math.min(CHUNK_SIZE, MAX_RAIDS_PER_RUN - attempted);
            final List<UUID> expiredRaidIds = this.raidRepository.findExpiredRaidIdsByStatus(
                    RaidStatus.SCHEDULED,
                    OffsetDateTime.now(this.systemClock),
                    PageRequest.of(0, pageSize)
            ).stream()
                    .filter(raidId -> !attemptedRaidIds.contains(raidId))
                    .toList();

            if (expiredRaidIds.isEmpty()) {
                if (totalCancelled > 0) {
                    log.info("expired SCHEDULED raid auto cancellation completed: cancelled={}", totalCancelled);
                }
                return;
            }

            for (final UUID raidId : expiredRaidIds) {
                attempted++;
                attemptedRaidIds.add(raidId);
                try {
                    if (this.raidAutoCompletionService.cancelExpiredScheduledRaid(raidId)) {
                        totalCancelled++;
                    }
                } catch (final RuntimeException e) {
                    log.warn("expired SCHEDULED raid auto cancellation failed: raidId={}", raidId, e);
                }
            }
        }

        log.warn("expired SCHEDULED raid auto cancellation run cap reached: attempted={}, cancelled={}",
                attempted, totalCancelled);
    }

    private void runCappedCompletionChunks() {
        long totalCompleted = 0L;
        int attempted = 0;
        final Set<UUID> attemptedRaidIds = new HashSet<>();

        while (attempted < MAX_RAIDS_PER_RUN) {
            final int pageSize = Math.min(CHUNK_SIZE, MAX_RAIDS_PER_RUN - attempted);
            final List<UUID> expiredRaidIds = this.raidRepository.findExpiredRaidIdsByStatus(
                    RaidStatus.ACTIVE,
                    OffsetDateTime.now(this.systemClock),
                    PageRequest.of(0, pageSize)
            ).stream()
                    .filter(raidId -> !attemptedRaidIds.contains(raidId))
                    .toList();

            if (expiredRaidIds.isEmpty()) {
                if (totalCompleted > 0) {
                    log.info("expired ACTIVE raid auto completion completed: completed={}", totalCompleted);
                }
                return;
            }

            for (final UUID raidId : expiredRaidIds) {
                attempted++;
                attemptedRaidIds.add(raidId);
                try {
                    if (this.raidAutoCompletionService.completeExpiredActiveRaid(raidId)) {
                        totalCompleted++;
                    }
                } catch (final RuntimeException e) {
                    log.warn("expired ACTIVE raid auto completion failed: raidId={}", raidId, e);
                }
            }
        }

        log.warn("expired ACTIVE raid auto completion run cap reached: attempted={}, completed={}",
                attempted, totalCompleted);
    }
}
