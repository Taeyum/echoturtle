package kr.echoturtle.monolithicapp.engagement.application;

import kr.echoturtle.monolithicapp.engagement.application.port.UserNicknameLookupPort;
import kr.echoturtle.monolithicapp.engagement.domain.Raid;
import kr.echoturtle.monolithicapp.engagement.domain.RaidStatus;
import kr.echoturtle.monolithicapp.engagement.domain.RaidType;
import kr.echoturtle.monolithicapp.engagement.dto.RaidResponse;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.ParticipationRepository;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.RaidRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

@ExtendWith(MockitoExtension.class)
class HomeServiceTest {

    @Mock
    private RaidRepository raidRepository;

    @Mock
    private ParticipationRepository participationRepository;

    @Mock
    private UserNicknameLookupPort userNicknameLookupPort;

    @Mock
    private Clock clock;

    @InjectMocks
    private HomeService homeService;

    @Test
    @DisplayName("홈 예정 레이드는 만료되지 않은 scheduled 레이드만 조회한다")
    void getIdle_usesVisibleScheduledRaidsOnly() {
        final Instant now = Instant.parse("2026-05-06T00:00:00Z");
        final OffsetDateTime nowAtUtc = OffsetDateTime.ofInstant(now, ZoneOffset.UTC);
        final UUID raidId = UUID.randomUUID();
        final UUID creatorId = UUID.randomUUID();
        final Raid upcomingRaid = Raid.builder()
                .id(raidId)
                .raidType(RaidType.CITIZEN)
                .creatorId(creatorId)
                .status(RaidStatus.SCHEDULED)
                .title("예정 레이드")
                .locationName("부산")
                .capacity(20)
                .scheduledAt(nowAtUtc.plusDays(1))
                .endAt(nowAtUtc.plusDays(1).plusHours(1))
                .build();

        given(this.clock.instant()).willReturn(now);
        given(this.clock.getZone()).willReturn(ZoneOffset.UTC);
        given(this.raidRepository.findFirst5VisibleByStatusInOrderByScheduledAtAsc(
                eq(List.of(RaidStatus.SCHEDULED)),
                eq(nowAtUtc),
                any(Pageable.class)
        )).willReturn(List.of(upcomingRaid));
        given(this.userNicknameLookupPort.findNicknamesByUserIds(Set.of(creatorId))).willReturn(Map.of(creatorId, "tester"));
        given(this.participationRepository.countGroupByRaidId(
                List.of(raidId),
                List.of(
                        kr.echoturtle.monolithicapp.engagement.domain.ParticipationStatus.APPLIED,
                        kr.echoturtle.monolithicapp.engagement.domain.ParticipationStatus.VERIFIED,
                        kr.echoturtle.monolithicapp.engagement.domain.ParticipationStatus.COMPLETED
                )
        )).willReturn(java.util.Collections.singletonList(new Object[]{raidId, 3L}));

        final List<RaidResponse> response = this.homeService.getIdle();

        assertThat(response).hasSize(1);
        assertThat(response.get(0).raidId()).isEqualTo(raidId);
        assertThat(response.get(0).expired()).isFalse();
        assertThat(response.get(0).currentParticipants()).isEqualTo(3);
        then(this.raidRepository).should().findFirst5VisibleByStatusInOrderByScheduledAtAsc(
                eq(List.of(RaidStatus.SCHEDULED)),
                eq(nowAtUtc),
                any(Pageable.class)
        );
    }
}
