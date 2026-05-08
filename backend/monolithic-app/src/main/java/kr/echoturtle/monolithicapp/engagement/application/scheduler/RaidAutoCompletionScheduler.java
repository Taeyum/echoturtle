package kr.echoturtle.monolithicapp.engagement.application.scheduler;

import kr.echoturtle.monolithicapp.engagement.application.RaidAutoCompletionService;
import kr.echoturtle.monolithicapp.engagement.domain.RaidStatus;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.RaidRepository;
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
     * 만료된 ACTIVE 레이드를 자동 완료 처리한다 — 매 분 0초.
     *
     * <p>분산락: {@code @SchedulerLock}으로 k3s 멀티 파드 환경에서 단일 파드만 cron 주기를 실행한다.
     * {@code lockAtMostFor = "PT50S"}: cron 주기(60초)보다 짧게 설정하여 비정상 종료 시 다음 주기 전 자동 해제.
     * {@code lockAtLeastFor = "PT5S"}: 너무 빠른 완료 후 즉시 재실행(duplicate run) 방지.</p>
     */
    @SchedulerLock(name = "engagement.raid-auto-completion", lockAtMostFor = "PT50S", lockAtLeastFor = "PT5S")
    @Scheduled(cron = "0 * * * * *", zone = "Asia/Seoul")
    public void completeExpiredActiveRaids() {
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
                    log.info("만료된 ACTIVE 레이드 자동 완료 스케줄 종료: {}건 처리", totalCompleted);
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
                } catch (RuntimeException e) {
                    log.warn("expired ACTIVE raid auto completion failed: raidId={}", raidId, e);
                }
            }
        }

        log.warn("expired ACTIVE raid auto completion run cap reached: attempted={}, completed={}",
                attempted, totalCompleted);
    }

    @SchedulerLock(name = "engagement.raid-auto-cancel-expired-scheduled", lockAtMostFor = "PT50S", lockAtLeastFor = "PT5S")
    @Scheduled(cron = "0 * * * * *", zone = "Asia/Seoul")
    public void cancelExpiredScheduledRaids() {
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
                } catch (RuntimeException e) {
                    log.warn("expired SCHEDULED raid auto cancellation failed: raidId={}", raidId, e);
                }
            }
        }

        log.warn("expired SCHEDULED raid auto cancellation run cap reached: attempted={}, cancelled={}",
                attempted, totalCancelled);
    }
}
