package kr.echoturtle.engagement.application;

import kr.echoturtle.engagement.application.event.RaidCompletedEvent;
import kr.echoturtle.engagement.domain.ParticipationStatus;
import kr.echoturtle.engagement.domain.Raid;
import kr.echoturtle.engagement.domain.RaidType;
import kr.echoturtle.engagement.infrastructure.persistence.EngagementParticipationRepository;
import kr.echoturtle.engagement.infrastructure.persistence.RaidRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentMatchers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * HostBonusSettlementCommand 단위 테스트.
 *
 * <p>실제 {@code @Transactional(REQUIRES_NEW)} 동작은 Spring container 가 필요하므로
 * 본 단위 테스트는 settle() 의 비즈니스 로직 (raid 조회 → verifiedCount 집계 →
 * awardCitizenHostBonus 위임 / 예외 재전파) 만 검증한다.</p>
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("HostBonusSettlementCommand 단위 테스트")
class HostBonusSettlementCommandTest {

    @Mock
    RaidRepository raidRepository;

    @Mock
    EngagementParticipationRepository participationRepository;

    @Mock
    TurtleStatsService turtleStatsService;

    @InjectMocks
    HostBonusSettlementCommand command;

    private static final UUID RAID_ID = UUID.randomUUID();
    private static final UUID HOST_ID = UUID.randomUUID();

    private static RaidCompletedEvent event() {
        return new RaidCompletedEvent(
                RAID_ID,
                RaidType.CITIZEN,
                OffsetDateTime.now(ZoneOffset.UTC),
                List.of());
    }

    private static Raid citizenRaid() {
        return Raid.builder()
                .id(RAID_ID)
                .raidType(RaidType.CITIZEN)
                .creatorId(HOST_ID)
                .title("시민 raid")
                .capacity(30)
                .scheduledAt(OffsetDateTime.now(ZoneOffset.UTC).minusHours(1))
                .endAt(OffsetDateTime.now(ZoneOffset.UTC).minusMinutes(5))
                .build();
    }

    @Test
    @DisplayName("raid not found 면 정산을 skip 한다")
    void raidNotFound_skip() {
        when(raidRepository.findById(RAID_ID)).thenReturn(Optional.empty());

        command.settle(event());

        verify(participationRepository, never())
                .countByRaidIdAndStatusIn(eq(RAID_ID), ArgumentMatchers.<List<ParticipationStatus>>any());
        verify(turtleStatsService, never())
                .awardCitizenHostBonus(ArgumentMatchers.any(Raid.class), anyInt());
    }

    @Test
    @DisplayName("정상 시 verifiedCount 1회 집계 후 awardCitizenHostBonus 에 위임한다")
    void happyPath_delegatesToAwardCitizenHostBonus() {
        final Raid raid = citizenRaid();
        when(raidRepository.findById(RAID_ID)).thenReturn(Optional.of(raid));
        when(participationRepository.countByRaidIdAndStatusIn(
                eq(RAID_ID), eq(List.of(ParticipationStatus.VERIFIED))))
                .thenReturn(12L);

        command.settle(event());

        verify(participationRepository)
                .countByRaidIdAndStatusIn(eq(RAID_ID), eq(List.of(ParticipationStatus.VERIFIED)));
        verify(turtleStatsService).awardCitizenHostBonus(raid, 12);
    }

    @Test
    @DisplayName("verifiedCount 0 도 0 으로 위임 (skip 판단은 awardCitizenHostBonus 책임)")
    void zeroVerified_stillDelegates() {
        final Raid raid = citizenRaid();
        when(raidRepository.findById(RAID_ID)).thenReturn(Optional.of(raid));
        when(participationRepository.countByRaidIdAndStatusIn(
                eq(RAID_ID), eq(List.of(ParticipationStatus.VERIFIED))))
                .thenReturn(0L);

        command.settle(event());

        verify(turtleStatsService).awardCitizenHostBonus(raid, 0);
    }

    @Test
    @DisplayName("정산 중 발생한 RuntimeException 은 호출자에게 전파한다 — tx interceptor 가 rollback 책임")
    void runtimeException_propagatesToCaller() {
        final Raid raid = citizenRaid();
        when(raidRepository.findById(RAID_ID)).thenReturn(Optional.of(raid));
        when(participationRepository.countByRaidIdAndStatusIn(
                eq(RAID_ID), eq(List.of(ParticipationStatus.VERIFIED))))
                .thenReturn(15L);
        org.mockito.Mockito.doThrow(new RuntimeException("addPoints lock timeout"))
                .when(turtleStatsService).awardCitizenHostBonus(raid, 15);

        assertThatThrownBy(() -> command.settle(event()))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("addPoints lock timeout");
    }
}
