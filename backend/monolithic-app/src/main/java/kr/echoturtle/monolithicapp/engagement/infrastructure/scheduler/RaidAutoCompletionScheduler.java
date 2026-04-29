package kr.echoturtle.monolithicapp.engagement.infrastructure.scheduler;

import kr.echoturtle.monolithicapp.engagement.application.RaidAutoCompletionService;
import kr.echoturtle.monolithicapp.engagement.domain.RaidStatus;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.RaidRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class RaidAutoCompletionScheduler {

    private static final int CHUNK_SIZE = 100;

    private final RaidRepository raidRepository;
    private final RaidAutoCompletionService raidAutoCompletionService;

    @Scheduled(cron = "0 * * * * *", zone = "Asia/Seoul")
    public void completeExpiredActiveRaids() {
        long totalCompleted = 0L;

        while (true) {
            final List<UUID> expiredRaidIds = this.raidRepository.findExpiredRaidIdsByStatus(
                    RaidStatus.ACTIVE,
                    OffsetDateTime.now(),
                    PageRequest.of(0, CHUNK_SIZE)
            );
            if (expiredRaidIds.isEmpty()) {
                if (totalCompleted > 0) {
                    log.info("만료된 ACTIVE 레이드 자동 완료 스케줄 종료: {}건 처리", totalCompleted);
                }
                return;
            }

            for (final UUID raidId : expiredRaidIds) {
                if (this.raidAutoCompletionService.completeExpiredActiveRaid(raidId)) {
                    totalCompleted++;
                }
            }
        }
    }
}
