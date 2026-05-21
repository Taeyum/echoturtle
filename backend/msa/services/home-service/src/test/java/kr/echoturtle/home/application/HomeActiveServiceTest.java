package kr.echoturtle.home.application;

import kr.echoturtle.home.dto.HomeActiveResponse;
import kr.echoturtle.home.infrastructure.engagement.ActiveRaidClient;
import kr.echoturtle.home.infrastructure.engagement.ActiveRaidResponse;
import kr.echoturtle.home.infrastructure.engagement.CumulativeOfficialParticipantCountClient;
import kr.echoturtle.home.infrastructure.engagement.ParticipantsCountClient;
import kr.echoturtle.home.infrastructure.robotcollection.CumulativeOfficialCountClient;
import kr.echoturtle.home.infrastructure.robotcollection.TodayStatsClient;
import kr.echoturtle.home.infrastructure.robotdevice.ActivePositionItem;
import kr.echoturtle.home.infrastructure.robotdevice.ActivePositionsClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link HomeActiveService} 단위 테스트.
 *
 * <p>Mock 클라이언트를 주입하여 composite 조합 로직을 검증한다.
 * Happy : Edge : Negative = 40 : 30 : 30.</p>
 *
 * @since 2026-05-18
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("HomeActiveService 단위 테스트")
class HomeActiveServiceTest {

    @Mock
    private ActiveRaidClient activeRaidClient;
    @Mock
    private ParticipantsCountClient participantsCountClient;
    @Mock
    private TodayStatsClient todayStatsClient;
    @Mock
    private CumulativeOfficialCountClient cumulativeOfficialCountClient;
    @Mock
    private CumulativeOfficialParticipantCountClient cumulativeOfficialParticipantCountClient;
    @Mock
    private ActivePositionsClient activePositionsClient;

    private HomeActiveService service;

    @BeforeEach
    void setUp() {
        this.service = new HomeActiveService(
                this.activeRaidClient,
                this.participantsCountClient,
                this.todayStatsClient,
                this.cumulativeOfficialCountClient,
                this.cumulativeOfficialParticipantCountClient,
                this.activePositionsClient
        );
    }

    // ─── Happy Path (40%) ─────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: 활성 레이드 존재 + 전체 downstream 정상")
    class HappyCase {

        @Test
        @DisplayName("활성 OFFICIAL 레이드 존재 시 hasActiveRaid=true + officialParticipantCount 포함 필드 조합 정상")
        void getActiveComposite_활성레이드존재_정상조합() {
            // given
            final UUID raidId = UUID.randomUUID();
            final ActiveRaidResponse raid = buildActiveRaid(raidId);

            when(activeRaidClient.findActiveOfficialRaid()).thenReturn(Optional.of(raid));
            when(todayStatsClient.getTotalCollectedToday()).thenReturn(50L);
            when(cumulativeOfficialCountClient.count()).thenReturn(300L);
            when(cumulativeOfficialParticipantCountClient.count()).thenReturn(250L);
            when(participantsCountClient.countParticipants(raidId)).thenReturn(12L);
            when(activePositionsClient.findActivePositions(raidId)).thenReturn(List.of(
                    new ActivePositionItem(UUID.randomUUID(), "TURTLE-001", "거북이1",
                            new ActivePositionItem.Location(37.5, 127.0))
            ));

            // when
            final HomeActiveResponse response = service.getActiveComposite();

            // then
            assertThat(response.hasActiveRaid()).isTrue();
            assertThat(response.activeRaid()).isNotNull();
            assertThat(response.activeRaid().raidId()).isEqualTo(raidId);
            assertThat(response.activeRaid().verifiedParticipants()).isEqualTo(12L);
            assertThat(response.todayStats().totalCollected()).isEqualTo(50L);
            assertThat(response.todayStats().totalParticipants()).isEqualTo(12L);
            assertThat(response.cumulativeStats().officialCollectedCount()).isEqualTo(300L);
            assertThat(response.cumulativeStats().officialParticipantCount()).isEqualTo(250L);
            assertThat(response.robots()).hasSize(1);
            assertThat(response.robots().get(0).robotCode()).isEqualTo("TURTLE-001");
        }

        @Test
        @DisplayName("활성 레이드 없음 — hasActiveRaid=false + activeRaid=null + participants=0")
        void getActiveComposite_활성레이드없음_기본값() {
            // given
            when(activeRaidClient.findActiveOfficialRaid()).thenReturn(Optional.empty());
            when(todayStatsClient.getTotalCollectedToday()).thenReturn(10L);
            when(cumulativeOfficialCountClient.count()).thenReturn(0L);
            when(cumulativeOfficialParticipantCountClient.count()).thenReturn(0L);
            when(activePositionsClient.findActivePositions(isNull())).thenReturn(List.of());

            // when
            final HomeActiveResponse response = service.getActiveComposite();

            // then
            assertThat(response.hasActiveRaid()).isFalse();
            assertThat(response.activeRaid()).isNull();
            assertThat(response.todayStats().totalParticipants()).isEqualTo(0L);
            assertThat(response.cumulativeStats().officialParticipantCount()).isEqualTo(0L);
            verify(participantsCountClient, never()).countParticipants(any());
        }
    }

    // ─── Edge Case (30%) ──────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 경계 시나리오")
    class EdgeCase {

        @Test
        @DisplayName("로봇 location null — RobotSummary.location 은 null lat/lng 로 생성")
        void getActiveComposite_로봇location_null() {
            // given
            final UUID raidId = UUID.randomUUID();
            when(activeRaidClient.findActiveOfficialRaid()).thenReturn(Optional.of(buildActiveRaid(raidId)));
            when(todayStatsClient.getTotalCollectedToday()).thenReturn(0L);
            when(cumulativeOfficialCountClient.count()).thenReturn(0L);
            when(cumulativeOfficialParticipantCountClient.count()).thenReturn(0L);
            when(participantsCountClient.countParticipants(raidId)).thenReturn(0L);
            when(activePositionsClient.findActivePositions(raidId)).thenReturn(List.of(
                    new ActivePositionItem(UUID.randomUUID(), "TURTLE-002", "거북이2", null)
            ));

            // when
            final HomeActiveResponse response = service.getActiveComposite();

            // then
            assertThat(response.robots()).hasSize(1);
            assertThat(response.robots().get(0).location().lat()).isNull();
            assertThat(response.robots().get(0).location().lng()).isNull();
        }

        @Test
        @DisplayName("활성 레이드 location null — ActiveRaidSummary.location 은 null 필드로 생성")
        void getActiveComposite_레이드location_null() {
            // given
            final UUID raidId = UUID.randomUUID();
            final ActiveRaidResponse raidWithNullLocation = new ActiveRaidResponse(
                    raidId, "OFFICIAL", "레이드 타이틀", null, 20,
                    OffsetDateTime.now(), OffsetDateTime.now().plusHours(2)
            );
            when(activeRaidClient.findActiveOfficialRaid()).thenReturn(Optional.of(raidWithNullLocation));
            when(todayStatsClient.getTotalCollectedToday()).thenReturn(0L);
            when(cumulativeOfficialCountClient.count()).thenReturn(0L);
            when(cumulativeOfficialParticipantCountClient.count()).thenReturn(0L);
            when(participantsCountClient.countParticipants(raidId)).thenReturn(0L);
            when(activePositionsClient.findActivePositions(raidId)).thenReturn(List.of());

            // when
            final HomeActiveResponse response = service.getActiveComposite();

            // then
            assertThat(response.activeRaid().location().name()).isNull();
            assertThat(response.activeRaid().location().lat()).isNull();
        }

        @Test
        @DisplayName("수거/참여 통계 모두 0 — 0 값 그대로 반환")
        void getActiveComposite_모든수거통계_zero() {
            // given
            when(activeRaidClient.findActiveOfficialRaid()).thenReturn(Optional.empty());
            when(todayStatsClient.getTotalCollectedToday()).thenReturn(0L);
            when(cumulativeOfficialCountClient.count()).thenReturn(0L);
            when(cumulativeOfficialParticipantCountClient.count()).thenReturn(0L);
            when(activePositionsClient.findActivePositions(isNull())).thenReturn(List.of());

            // when
            final HomeActiveResponse response = service.getActiveComposite();

            // then
            assertThat(response.todayStats().totalCollected()).isEqualTo(0L);
            assertThat(response.cumulativeStats().officialCollectedCount()).isEqualTo(0L);
            assertThat(response.cumulativeStats().officialParticipantCount()).isEqualTo(0L);
        }
    }

    // ─── Negative Case (30%) ──────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: downstream 장애 시나리오 (fallback 값 수신)")
    class NegativeCase {

        @Test
        @DisplayName("engagement-service 장애(fallback empty) — hasActiveRaid=false + 나머지 정상")
        void getActiveComposite_engagement장애_fallback() {
            // given — activeRaidClient fallback 으로 empty 반환
            when(activeRaidClient.findActiveOfficialRaid()).thenReturn(Optional.empty());
            when(todayStatsClient.getTotalCollectedToday()).thenReturn(20L);
            when(cumulativeOfficialCountClient.count()).thenReturn(150L);
            when(cumulativeOfficialParticipantCountClient.count()).thenReturn(0L);   // fallback
            when(activePositionsClient.findActivePositions(isNull())).thenReturn(List.of());

            // when
            final HomeActiveResponse response = service.getActiveComposite();

            // then
            assertThat(response.hasActiveRaid()).isFalse();
            assertThat(response.todayStats().totalCollected()).isEqualTo(20L);
            assertThat(response.cumulativeStats().officialCollectedCount()).isEqualTo(150L);
            assertThat(response.cumulativeStats().officialParticipantCount()).isEqualTo(0L);
            verify(participantsCountClient, never()).countParticipants(any());
        }

        @Test
        @DisplayName("robot-collection-service today-stats 장애(fallback 0) — totalCollected=0 + 나머지 정상")
        void getActiveComposite_todayStats장애_fallback() {
            // given — todayStatsClient fallback 으로 0 반환
            final UUID raidId = UUID.randomUUID();
            when(activeRaidClient.findActiveOfficialRaid()).thenReturn(Optional.of(buildActiveRaid(raidId)));
            when(todayStatsClient.getTotalCollectedToday()).thenReturn(0L);   // fallback
            when(cumulativeOfficialCountClient.count()).thenReturn(100L);
            when(cumulativeOfficialParticipantCountClient.count()).thenReturn(80L);
            when(participantsCountClient.countParticipants(raidId)).thenReturn(5L);
            when(activePositionsClient.findActivePositions(raidId)).thenReturn(List.of());

            // when
            final HomeActiveResponse response = service.getActiveComposite();

            // then
            assertThat(response.todayStats().totalCollected()).isEqualTo(0L);
            assertThat(response.hasActiveRaid()).isTrue();
            assertThat(response.cumulativeStats().officialCollectedCount()).isEqualTo(100L);
            assertThat(response.cumulativeStats().officialParticipantCount()).isEqualTo(80L);
        }

        @Test
        @DisplayName("engagement cumulative-participants 장애(fallback 0) — officialParticipantCount=0 + 나머지 정상")
        void getActiveComposite_cumulativeParticipants장애_fallback() {
            // given — cumulativeOfficialParticipantCountClient fallback 으로 0 반환
            final UUID raidId = UUID.randomUUID();
            when(activeRaidClient.findActiveOfficialRaid()).thenReturn(Optional.of(buildActiveRaid(raidId)));
            when(todayStatsClient.getTotalCollectedToday()).thenReturn(30L);
            when(cumulativeOfficialCountClient.count()).thenReturn(200L);
            when(cumulativeOfficialParticipantCountClient.count()).thenReturn(0L);  // fallback
            when(participantsCountClient.countParticipants(raidId)).thenReturn(7L);
            when(activePositionsClient.findActivePositions(raidId)).thenReturn(List.of());

            // when
            final HomeActiveResponse response = service.getActiveComposite();

            // then
            assertThat(response.cumulativeStats().officialParticipantCount()).isEqualTo(0L);
            assertThat(response.hasActiveRaid()).isTrue();
            assertThat(response.cumulativeStats().officialCollectedCount()).isEqualTo(200L);
        }

        @Test
        @DisplayName("robot-device-service 장애(fallback 빈목록) — robots=[] + 나머지 정상")
        void getActiveComposite_robotDevice장애_fallback() {
            // given — activePositionsClient fallback 으로 빈 목록 반환
            final UUID raidId = UUID.randomUUID();
            when(activeRaidClient.findActiveOfficialRaid()).thenReturn(Optional.of(buildActiveRaid(raidId)));
            when(todayStatsClient.getTotalCollectedToday()).thenReturn(30L);
            when(cumulativeOfficialCountClient.count()).thenReturn(200L);
            when(cumulativeOfficialParticipantCountClient.count()).thenReturn(160L);
            when(participantsCountClient.countParticipants(raidId)).thenReturn(7L);
            when(activePositionsClient.findActivePositions(raidId)).thenReturn(List.of());  // fallback

            // when
            final HomeActiveResponse response = service.getActiveComposite();

            // then
            assertThat(response.robots()).isEmpty();
            assertThat(response.hasActiveRaid()).isTrue();
            assertThat(response.todayStats().totalCollected()).isEqualTo(30L);
        }
    }

    private static ActiveRaidResponse buildActiveRaid(final UUID raidId) {
        return new ActiveRaidResponse(
                raidId,
                "OFFICIAL",
                "테스트 레이드",
                new ActiveRaidResponse.Location("공원", 37.5, 127.0),
                30,
                OffsetDateTime.now(),
                OffsetDateTime.now().plusHours(3)
        );
    }
}
