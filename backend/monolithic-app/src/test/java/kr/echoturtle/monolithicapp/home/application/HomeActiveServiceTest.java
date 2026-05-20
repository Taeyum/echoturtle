package kr.echoturtle.monolithicapp.home.application;

import kr.echoturtle.monolithicapp.engagement.domain.Raid;
import kr.echoturtle.monolithicapp.engagement.domain.RaidStatus;
import kr.echoturtle.monolithicapp.engagement.domain.RaidType;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.ParticipationRepository;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.RaidRepository;
import kr.echoturtle.monolithicapp.home.domain.motto.MottoPolicy;
import kr.echoturtle.monolithicapp.home.dto.HomeActiveResponse;
import kr.echoturtle.monolithicapp.iot.application.port.out.TrashDetectionRepository;
import kr.echoturtle.monolithicapp.robotcollection.application.CollectionStatsService;
import kr.echoturtle.monolithicapp.robotcollection.dto.TodayStatsResponse;
import kr.echoturtle.monolithicapp.robotdevice.application.RobotDeviceQueryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;

@ExtendWith(MockitoExtension.class)
class HomeActiveServiceTest {

    @Mock
    private RaidRepository raidRepository;

    @Mock
    private ParticipationRepository participationRepository;

    @Mock
    private CollectionStatsService collectionStatsService;

    @Mock
    private TrashDetectionRepository trashDetectionRepository;

    @Mock
    private RobotDeviceQueryService robotDeviceQueryService;

    @Mock
    private MottoPolicy mottoPolicy;

    private final Clock clock = Clock.fixed(Instant.parse("2026-04-25T09:00:00Z"), ZoneOffset.UTC);

    private HomeActiveService homeActiveService;

    @BeforeEach
    void setUp() {
        this.homeActiveService = new HomeActiveService(
                this.raidRepository,
                this.participationRepository,
                this.collectionStatsService,
                this.trashDetectionRepository,
                this.robotDeviceQueryService,
                this.mottoPolicy,
                this.clock
        );
    }

    @Test
    @DisplayName("활성 공식 레이드가 있으면 v2 composite 응답을 반환한다")
    void getActiveComposite_withOfficialActiveRaid_returnsComposite() {
        final UUID raidId = UUID.randomUUID();
        final Raid raid = Raid.builder()
                .id(raidId)
                .raidType(RaidType.OFFICIAL)
                .title("공식 레이드")
                .capacity(30)
                .scheduledAt(OffsetDateTime.parse("2026-04-25T10:00:00Z"))
                .build();
        raid.activate(OffsetDateTime.parse("2026-04-25T10:00:00Z"));

        given(this.raidRepository.findTopByRaidTypeAndStatusOrderByStartAtDesc(
                RaidType.OFFICIAL, RaidStatus.ACTIVE)).willReturn(Optional.of(raid));
        given(this.collectionStatsService.today())
                .willReturn(new TodayStatsResponse(
                        LocalDate.of(2026, 4, 25),
                        new TodayStatsResponse.TodayStats(12L, 2, 0, null, List.of())));
        given(this.trashDetectionRepository.countOfficialCollectedDetections()).willReturn(99L);
        given(this.participationRepository.countByRaidTypeAndStatusIn(eq(RaidType.OFFICIAL), any()))
                .willReturn(15L);
        given(this.participationRepository.countByRaidIdAndStatusIn(eq(raidId), any()))
                .willReturn(7L);
        given(this.robotDeviceQueryService.findActivePositions(Optional.of(raidId))).willReturn(List.of());
        given(this.mottoPolicy.generate(any())).willReturn("함께 참여 중");

        final HomeActiveResponse response = this.homeActiveService.getActiveComposite();

        assertThat(response.hasActiveRaid()).isTrue();
        assertThat(response.todayStats().totalCollected()).isEqualTo(12L);
        assertThat(response.todayStats().totalParticipants()).isEqualTo(7L);
        assertThat(response.cumulativeStats().officialCollectedCount()).isEqualTo(99L);
        assertThat(response.cumulativeStats().officialParticipantCount()).isEqualTo(15L);
        assertThat(response.activeRaid().raidId()).isEqualTo(raidId);
        assertThat(response.activeRaid().verifiedParticipants()).isEqualTo(7L);
        assertThat(response.mottoMessage()).isEqualTo("함께 참여 중");
    }

    @Test
    @DisplayName("활성 공식 레이드가 없으면 activeRaid 없이 composite 응답을 반환한다")
    void getActiveComposite_withoutOfficialActiveRaid_returnsIdleComposite() {
        given(this.raidRepository.findTopByRaidTypeAndStatusOrderByStartAtDesc(
                RaidType.OFFICIAL, RaidStatus.ACTIVE)).willReturn(Optional.empty());
        given(this.collectionStatsService.today())
                .willReturn(new TodayStatsResponse(
                        LocalDate.of(2026, 4, 25),
                        new TodayStatsResponse.TodayStats(0L, 0, 0, null, List.of())));
        given(this.trashDetectionRepository.countOfficialCollectedDetections()).willReturn(99L);
        given(this.participationRepository.countByRaidTypeAndStatusIn(eq(RaidType.OFFICIAL), any()))
                .willReturn(15L);
        given(this.robotDeviceQueryService.findActivePositions(Optional.empty())).willReturn(List.of());
        given(this.mottoPolicy.generate(any())).willReturn("오늘도 시작해요");

        final HomeActiveResponse response = this.homeActiveService.getActiveComposite();

        assertThat(response.hasActiveRaid()).isFalse();
        assertThat(response.activeRaid()).isNull();
        assertThat(response.todayStats().totalParticipants()).isZero();
        assertThat(response.cumulativeStats().officialCollectedCount()).isEqualTo(99L);
        assertThat(response.mottoMessage()).isEqualTo("오늘도 시작해요");
    }
}
