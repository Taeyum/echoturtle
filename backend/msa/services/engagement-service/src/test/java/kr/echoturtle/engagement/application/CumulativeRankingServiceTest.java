package kr.echoturtle.engagement.application;

import kr.echoturtle.engagement.application.dto.CumulativeRankingResponse;
import kr.echoturtle.engagement.application.port.UserLookupPort;
import kr.echoturtle.engagement.application.port.UserLookupPort.UserLookupResult;
import kr.echoturtle.engagement.application.port.UserLookupPort.UserSummaryView;
import kr.echoturtle.engagement.domain.CumulativeRankingSnapshot;
import kr.echoturtle.engagement.domain.TurtleStats;
import kr.echoturtle.engagement.infrastructure.persistence.CumulativeRankingSnapshotRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * CumulativeRankingService 단위 테스트.
 *
 * <p>getCumulative 조회 흐름, refreshDailyCumulativeSnapshot 재산정, user-service 장애 시
 * graceful degradation 을 검증한다.</p>
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("CumulativeRankingService 단위 테스트")
class CumulativeRankingServiceTest {

    @Mock
    CumulativeRankingSnapshotRepository rankingRepository;

    @Mock
    TurtleStatsService turtleStatsService;

    @Mock
    UserLookupPort userLookupPort;

    @InjectMocks
    CumulativeRankingService service;

    private static final LocalDate TODAY = LocalDate.of(2026, 5, 18);
    private static final UUID USER_A = UUID.randomUUID();
    private static final UUID USER_B = UUID.randomUUID();

    // ─── Happy Path ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: 정상 조회")
    class HappyPath {

        @Test
        @DisplayName("getCumulative — snapshotDate null이면 오늘 날짜로 스냅샷 조회한다")
        void getCumulative_nullDate_usesToday() {
            // given
            final CumulativeRankingSnapshot snap = snapshot(TODAY, USER_A, 1, 300);
            when(rankingRepository.findFirstBySnapshotDateLessThanEqualOrderBySnapshotDateDesc(any()))
                    .thenReturn(Optional.of(snap));
            when(rankingRepository.findBySnapshotDateOrderByPointsDescRankAsc(any(), any(Pageable.class)))
                    .thenReturn(List.of(snap));
            when(userLookupPort.findAllByIds(anyList()))
                    .thenReturn(new UserLookupResult.Ok(Map.of(USER_A, summary(USER_A, "유저A"))));

            // when
            final CumulativeRankingResponse result = service.getCumulative(null, 20, null);

            // then
            assertThat(result.entries()).hasSize(1);
            assertThat(result.entries().get(0).nickname()).isEqualTo("유저A");
            assertThat(result.myEntry()).isNull();
        }

        @Test
        @DisplayName("getCumulative — viewerId 가 있으면 myEntry 를 반환한다")
        void getCumulative_withViewerId_populatesMyEntry() {
            // given
            final CumulativeRankingSnapshot snap = snapshot(TODAY, USER_A, 1, 300);
            when(rankingRepository.findFirstBySnapshotDateLessThanEqualOrderBySnapshotDateDesc(any()))
                    .thenReturn(Optional.of(snap));
            when(rankingRepository.findBySnapshotDateOrderByPointsDescRankAsc(any(), any(Pageable.class)))
                    .thenReturn(List.of(snap));
            when(rankingRepository.findById(any()))
                    .thenReturn(Optional.of(snap));
            when(userLookupPort.findAllByIds(anyList()))
                    .thenReturn(new UserLookupResult.Ok(Map.of(USER_A, summary(USER_A, "유저A"))));

            // when
            final CumulativeRankingResponse result = service.getCumulative(TODAY, 20, USER_A);

            // then
            assertThat(result.myEntry()).isNotNull();
            assertThat(result.myEntry().userId()).isEqualTo(USER_A);
        }

        @Test
        @DisplayName("refreshDailyCumulativeSnapshot — TurtleStats 목록으로 스냅샷을 재산정 저장한다")
        void refresh_withTurtleStats_savesSnapshots() {
            // given
            final TurtleStats statsA = TurtleStats.builder().userId(USER_A).build();
            final TurtleStats statsB = TurtleStats.builder().userId(USER_B).build();
            when(rankingRepository.deleteBySnapshotDate(TODAY)).thenReturn(0);
            when(turtleStatsService.findTopByPoints(100)).thenReturn(List.of(statsA, statsB));

            // when
            service.refreshDailyCumulativeSnapshot(TODAY);

            // then
            verify(rankingRepository).saveAll(any());
        }

        @Test
        @DisplayName("getCumulative — 스냅샷이 없으면 빈 entries 를 반환한다")
        void getCumulative_noSnapshots_returnsEmptyEntries() {
            // given
            when(rankingRepository.findFirstBySnapshotDateLessThanEqualOrderBySnapshotDateDesc(any()))
                    .thenReturn(Optional.empty());
            when(rankingRepository.findBySnapshotDateOrderByPointsDescRankAsc(any(), any(Pageable.class)))
                    .thenReturn(List.of());

            // when
            final CumulativeRankingResponse result = service.getCumulative(TODAY, 20, null);

            // then
            assertThat(result.entries()).isEmpty();
            assertThat(result.myEntry()).isNull();
        }
    }

    // ─── Edge Case ─────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 경계 조건")
    class EdgeCase {

        @Test
        @DisplayName("getCumulative — 사용자 스냅샷이 entries 에 없으면 myEntry 는 null")
        void getCumulative_viewerNotInEntries_myEntryIsNull() {
            // given
            final UUID notRankedUser = UUID.randomUUID();
            final CumulativeRankingSnapshot snap = snapshot(TODAY, USER_A, 1, 300);
            when(rankingRepository.findFirstBySnapshotDateLessThanEqualOrderBySnapshotDateDesc(any()))
                    .thenReturn(Optional.of(snap));
            when(rankingRepository.findBySnapshotDateOrderByPointsDescRankAsc(any(), any(Pageable.class)))
                    .thenReturn(List.of(snap));
            when(rankingRepository.findById(any())).thenReturn(Optional.empty());
            when(userLookupPort.findAllByIds(anyList()))
                    .thenReturn(new UserLookupResult.Ok(Map.of(USER_A, summary(USER_A, "유저A"))));

            // when
            final CumulativeRankingResponse result = service.getCumulative(TODAY, 20, notRankedUser);

            // then
            assertThat(result.myEntry()).isNull();
        }

        @Test
        @DisplayName("refreshDailyCumulativeSnapshot — TurtleStats 가 비어있으면 saveAll 을 호출하지 않는다")
        void refresh_emptyTurtleStats_doesNotSave() {
            // given
            when(rankingRepository.deleteBySnapshotDate(TODAY)).thenReturn(0);
            when(turtleStatsService.findTopByPoints(100)).thenReturn(List.of());

            // when
            service.refreshDailyCumulativeSnapshot(TODAY);

            // then
            verify(rankingRepository).deleteBySnapshotDate(TODAY);
            verify(rankingRepository, org.mockito.Mockito.never()).saveAll(any());
        }
    }

    // ─── Negative ──────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: user-service 장애 graceful degradation")
    class NegativeCase {

        @Test
        @DisplayName("user-service 응답 불능 시 nickname null 로 entries 를 반환한다")
        void getCumulative_userServiceDown_returnsNullNicknames() {
            // given
            final CumulativeRankingSnapshot snap = snapshot(TODAY, USER_A, 1, 300);
            when(rankingRepository.findFirstBySnapshotDateLessThanEqualOrderBySnapshotDateDesc(any()))
                    .thenReturn(Optional.of(snap));
            when(rankingRepository.findBySnapshotDateOrderByPointsDescRankAsc(any(), any(Pageable.class)))
                    .thenReturn(List.of(snap));
            when(userLookupPort.findAllByIds(anyList()))
                    .thenReturn(new UserLookupResult.UpstreamDown(new RuntimeException("timeout")));

            // when
            final CumulativeRankingResponse result = service.getCumulative(TODAY, 20, null);

            // then
            assertThat(result.entries()).hasSize(1);
            assertThat(result.entries().get(0).nickname()).isNull();
        }
    }

    // ─── Helper ────────────────────────────────────────────────────────────────

    private static CumulativeRankingSnapshot snapshot(
            final LocalDate date, final UUID userId, final int rank, final int points) {
        return CumulativeRankingSnapshot.builder()
                .snapshotDate(date)
                .userId(userId)
                .rank(rank)
                .points(points)
                .build();
    }

    private static UserSummaryView summary(final UUID id, final String nickname) {
        return new UserSummaryView(id, "REGISTERED", "USER", nickname);
    }
}
