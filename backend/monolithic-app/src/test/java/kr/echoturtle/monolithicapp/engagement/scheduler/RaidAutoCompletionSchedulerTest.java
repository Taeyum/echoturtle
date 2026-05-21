package kr.echoturtle.monolithicapp.engagement.scheduler;

import kr.echoturtle.monolithicapp.engagement.application.RaidAutoCompletionService;
import kr.echoturtle.monolithicapp.engagement.domain.RaidStatus;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.RaidRepository;
import kr.echoturtle.monolithicapp.engagement.application.scheduler.RaidAutoCompletionScheduler;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;

@ExtendWith(MockitoExtension.class)
class RaidAutoCompletionSchedulerTest {

    @Mock
    private RaidRepository raidRepository;

    @Mock
    private RaidAutoCompletionService raidAutoCompletionService;

    private final Clock systemClock = Clock.fixed(Instant.parse("2026-05-06T00:00:00Z"), ZoneOffset.UTC);

    @Test
    void completeExpiredActiveRaids_continuesWhenSingleRaidFails() {
        final RaidAutoCompletionScheduler scheduler =
                new RaidAutoCompletionScheduler(this.raidRepository, this.raidAutoCompletionService, this.systemClock);
        final UUID failedRaidId = UUID.randomUUID();
        final UUID completedRaidId = UUID.randomUUID();
        given(this.raidRepository.findExpiredRaidIdsByStatus(
                eq(RaidStatus.ACTIVE),
                any(OffsetDateTime.class),
                any(PageRequest.class)
        )).willReturn(List.of(failedRaidId, completedRaidId), List.of());
        willThrow(new IllegalStateException("boom"))
                .given(this.raidAutoCompletionService)
                .completeExpiredActiveRaid(failedRaidId);
        given(this.raidAutoCompletionService.completeExpiredActiveRaid(completedRaidId)).willReturn(true);

        scheduler.completeExpiredActiveRaids();

        then(this.raidAutoCompletionService).should().completeExpiredActiveRaid(failedRaidId);
        then(this.raidAutoCompletionService).should().completeExpiredActiveRaid(completedRaidId);
    }

    @Test
    void completeExpiredActiveRaids_doesNotRetrySameFailedRaidInSingleRun() {
        final RaidAutoCompletionScheduler scheduler =
                new RaidAutoCompletionScheduler(this.raidRepository, this.raidAutoCompletionService, this.systemClock);
        final UUID failedRaidId = UUID.randomUUID();
        given(this.raidRepository.findExpiredRaidIdsByStatus(
                eq(RaidStatus.ACTIVE),
                any(OffsetDateTime.class),
                any(PageRequest.class)
        )).willReturn(List.of(failedRaidId), List.of(failedRaidId));
        willThrow(new IllegalStateException("boom"))
                .given(this.raidAutoCompletionService)
                .completeExpiredActiveRaid(failedRaidId);

        scheduler.completeExpiredActiveRaids();

        then(this.raidAutoCompletionService).should().completeExpiredActiveRaid(failedRaidId);
    }

    @Test
    void cancelExpiredScheduledRaids_continuesWhenSingleRaidFails() {
        final RaidAutoCompletionScheduler scheduler =
                new RaidAutoCompletionScheduler(this.raidRepository, this.raidAutoCompletionService, this.systemClock);
        final UUID failedRaidId = UUID.randomUUID();
        final UUID cancelledRaidId = UUID.randomUUID();
        given(this.raidRepository.findExpiredRaidIdsByStatus(
                eq(RaidStatus.SCHEDULED),
                any(OffsetDateTime.class),
                any(PageRequest.class)
        )).willReturn(List.of(failedRaidId, cancelledRaidId), List.of());
        willThrow(new IllegalStateException("boom"))
                .given(this.raidAutoCompletionService)
                .cancelExpiredScheduledRaid(failedRaidId);
        given(this.raidAutoCompletionService.cancelExpiredScheduledRaid(cancelledRaidId)).willReturn(true);

        scheduler.cancelExpiredScheduledRaids();

        then(this.raidAutoCompletionService).should().cancelExpiredScheduledRaid(failedRaidId);
        then(this.raidAutoCompletionService).should().cancelExpiredScheduledRaid(cancelledRaidId);
    }
}
