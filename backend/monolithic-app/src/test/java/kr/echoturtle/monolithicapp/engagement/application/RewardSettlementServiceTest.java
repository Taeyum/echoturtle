package kr.echoturtle.monolithicapp.engagement.application;

import kr.echoturtle.monolithicapp.engagement.domain.Raid;
import kr.echoturtle.monolithicapp.engagement.domain.RaidStatus;
import kr.echoturtle.monolithicapp.engagement.domain.RaidType;
import kr.echoturtle.monolithicapp.engagement.event.RaidCompletedEvent;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.ParticipationRepository;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.RaidRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

@ExtendWith(MockitoExtension.class)
class RewardSettlementServiceTest {

    @Mock
    private RaidRepository raidRepository;

    @Mock
    private ParticipationRepository participationRepository;

    @Mock
    private TurtleExperienceService turtleExperienceService;

    @InjectMocks
    private RewardSettlementService rewardSettlementService;

    @Test
    @DisplayName("레이드 완료 이벤트 수신 시 VERIFIED 인원 수를 기준으로 주최자 보너스를 평가한다")
    void onRaidCompleted_awardsHostBonusWithVerifiedCount() {
        final UUID raidId = UUID.randomUUID();
        final Raid raid = Raid.builder()
                .id(raidId)
                .raidType(RaidType.CITIZEN)
                .creatorId(UUID.randomUUID())
                .status(RaidStatus.COMPLETED)
                .title("시민 클린업")
                .scheduledAt(OffsetDateTime.now().minusHours(2))
                .build();
        final RaidCompletedEvent event = new RaidCompletedEvent(raidId, OffsetDateTime.now(), java.util.List.of());

        given(this.raidRepository.findById(raidId)).willReturn(Optional.of(raid));
        given(this.participationRepository.countByRaidIdAndStatusIn(any(), any())).willReturn(12L);

        this.rewardSettlementService.onRaidCompleted(event);

        then(this.participationRepository).should().countByRaidIdAndStatusIn(raidId, List.of(
                kr.echoturtle.monolithicapp.engagement.domain.ParticipationStatus.VERIFIED
        ));
        then(this.turtleExperienceService).should().awardCitizenHostBonus(raid, 12);
    }
}
