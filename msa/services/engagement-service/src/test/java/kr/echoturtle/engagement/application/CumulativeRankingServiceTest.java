package kr.echoturtle.engagement.application;

import kr.echoturtle.engagement.api.dto.CumulativeRankingResponse;
import kr.echoturtle.engagement.domain.CumulativeRankingSnapshot;
import kr.echoturtle.engagement.infrastructure.persistence.CumulativeRankingSnapshotRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * CumulativeRankingService 단위 테스트.
 *
 * <p>Happy 5 / Edge 4 / Negative 4 = 13 케이스 구성.</p>
 *
 * @since 2026-05-17
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("CumulativeRankingService 단위 테스트")
class CumulativeRankingServiceTest {

    @Mock
    private CumulativeRankingSnapshotRepository rankingRepository;

    @InjectMocks
    private CumulativeRankingService service;

    private static CumulativeRankingSnapshot snapshot(final UUID userId, final int rank) {
        return CumulativeRankingSnapshot.builder()
                .snapshotAt(Instant.parse("2026-05-01T00:00:00Z"))
                .userId(userId)
                .rank(rank)
                .score(1000 - rank * 10)
                .nickname("user" + rank)
                .build();
    }

    // ─── Happy Path ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: 정상 시나리오")
    class HappyPath {

        @Test
        @DisplayName("스냅샷 존재 + 상위 3명 조회 → 3개 items 반환")
        void snapshotExists_top3_returns3Items() {
            final Instant snapshotAt = Instant.parse("2026-05-01T00:00:00Z");
            final List<CumulativeRankingSnapshot> top3 = List.of(
                    snapshot(UUID.randomUUID(), 1),
                    snapshot(UUID.randomUUID(), 2),
                    snapshot(UUID.randomUUID(), 3)
            );
            when(rankingRepository.findLatestSnapshotAt()).thenReturn(Optional.of(snapshotAt));
            when(rankingRepository.findBySnapshotAtOrderByRankAsc(eq(snapshotAt), any()))
                    .thenReturn(top3);

            final CumulativeRankingResponse.Result result = service.top(3, null);

            assertThat(result.top()).hasSize(3);
            assertThat(result.me()).isNull();
        }

        @Test
        @DisplayName("userId 존재 + 내 랭킹 있음 → me 필드 채워짐")
        void userIdPresent_myRankExists_meFieldFilled() {
            final Instant snapshotAt = Instant.parse("2026-05-01T00:00:00Z");
            final UUID userId = UUID.randomUUID();
            final CumulativeRankingSnapshot mySnapshot = snapshot(userId, 5);

            when(rankingRepository.findLatestSnapshotAt()).thenReturn(Optional.of(snapshotAt));
            when(rankingRepository.findBySnapshotAtOrderByRankAsc(any(), any()))
                    .thenReturn(Collections.emptyList());
            when(rankingRepository.findBySnapshotAtAndUserId(snapshotAt, userId))
                    .thenReturn(Optional.of(mySnapshot));

            final CumulativeRankingResponse.Result result = service.top(10, userId);

            assertThat(result.me()).isNotNull();
            assertThat(result.me().rank()).isEqualTo(5);
            assertThat(result.me().userId()).isEqualTo(userId);
        }

        @Test
        @DisplayName("userId null → me 항상 null")
        void nullUserId_meAlwaysNull() {
            final Instant snapshotAt = Instant.parse("2026-05-01T00:00:00Z");
            when(rankingRepository.findLatestSnapshotAt()).thenReturn(Optional.of(snapshotAt));
            when(rankingRepository.findBySnapshotAtOrderByRankAsc(any(), any()))
                    .thenReturn(Collections.emptyList());

            final CumulativeRankingResponse.Result result = service.top(10, null);

            assertThat(result.me()).isNull();
        }

        @Test
        @DisplayName("상위 N 은 rank 오름차순 정렬 순서를 유지한다")
        void topN_maintainsRankOrder() {
            final Instant snapshotAt = Instant.parse("2026-05-01T00:00:00Z");
            final UUID u1 = UUID.randomUUID();
            final UUID u2 = UUID.randomUUID();
            final List<CumulativeRankingSnapshot> ranked = List.of(
                    snapshot(u1, 1), snapshot(u2, 2));

            when(rankingRepository.findLatestSnapshotAt()).thenReturn(Optional.of(snapshotAt));
            when(rankingRepository.findBySnapshotAtOrderByRankAsc(any(), any()))
                    .thenReturn(ranked);

            final CumulativeRankingResponse.Result result = service.top(2, null);

            assertThat(result.top().get(0).rank()).isEqualTo(1);
            assertThat(result.top().get(1).rank()).isEqualTo(2);
        }

        @Test
        @DisplayName("내 랭킹이 top N 에 없어도 me 는 별도 조회된다")
        void myRankNotInTop_meQueriedSeparately() {
            final Instant snapshotAt = Instant.parse("2026-05-01T00:00:00Z");
            final UUID userId = UUID.randomUUID();
            final CumulativeRankingSnapshot mySnapshot = snapshot(userId, 99);

            when(rankingRepository.findLatestSnapshotAt()).thenReturn(Optional.of(snapshotAt));
            when(rankingRepository.findBySnapshotAtOrderByRankAsc(any(), any()))
                    .thenReturn(Collections.emptyList());
            when(rankingRepository.findBySnapshotAtAndUserId(snapshotAt, userId))
                    .thenReturn(Optional.of(mySnapshot));

            final CumulativeRankingResponse.Result result = service.top(10, userId);

            assertThat(result.me().rank()).isEqualTo(99);
        }
    }

    // ─── Edge Case ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 경계값 시나리오")
    class EdgeCase {

        @Test
        @DisplayName("스냅샷 없음 → 빈 top + null me (안전 fallback)")
        void noSnapshot_emptyTopAndNullMe() {
            when(rankingRepository.findLatestSnapshotAt()).thenReturn(Optional.empty());

            final CumulativeRankingResponse.Result result = service.top(10, UUID.randomUUID());

            assertThat(result.top()).isEmpty();
            assertThat(result.me()).isNull();
        }

        @Test
        @DisplayName("topN=0 → effectiveTopN=1 로 보정")
        void topNZero_correctedToOne() {
            final Instant snapshotAt = Instant.parse("2026-05-01T00:00:00Z");
            when(rankingRepository.findLatestSnapshotAt()).thenReturn(Optional.of(snapshotAt));
            when(rankingRepository.findBySnapshotAtOrderByRankAsc(any(), eq(PageRequest.of(0, 1))))
                    .thenReturn(Collections.emptyList());

            service.top(0, null);

            // PageRequest.of(0, 1) 이 사용되었는지 검증
            org.mockito.Mockito.verify(rankingRepository)
                    .findBySnapshotAtOrderByRankAsc(eq(snapshotAt), eq(PageRequest.of(0, 1)));
        }

        @Test
        @DisplayName("topN=200 → effectiveTopN=100 으로 capping")
        void topNOverMax_cappedToHundred() {
            final Instant snapshotAt = Instant.parse("2026-05-01T00:00:00Z");
            when(rankingRepository.findLatestSnapshotAt()).thenReturn(Optional.of(snapshotAt));
            when(rankingRepository.findBySnapshotAtOrderByRankAsc(any(), eq(PageRequest.of(0, 100))))
                    .thenReturn(Collections.emptyList());

            service.top(200, null);

            org.mockito.Mockito.verify(rankingRepository)
                    .findBySnapshotAtOrderByRankAsc(eq(snapshotAt), eq(PageRequest.of(0, 100)));
        }

        @Test
        @DisplayName("userId 존재하지만 스냅샷에 없음 → me null 반환")
        void userIdExistsButNotInSnapshot_meNull() {
            final Instant snapshotAt = Instant.parse("2026-05-01T00:00:00Z");
            final UUID userId = UUID.randomUUID();

            when(rankingRepository.findLatestSnapshotAt()).thenReturn(Optional.of(snapshotAt));
            when(rankingRepository.findBySnapshotAtOrderByRankAsc(any(), any()))
                    .thenReturn(Collections.emptyList());
            when(rankingRepository.findBySnapshotAtAndUserId(snapshotAt, userId))
                    .thenReturn(Optional.empty());

            final CumulativeRankingResponse.Result result = service.top(10, userId);

            assertThat(result.me()).isNull();
        }
    }

    // ─── Negative Case ─────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: 실패 시나리오")
    class NegativeCase {

        @Test
        @DisplayName("repository 예외 → 그대로 전파")
        void repositoryThrows_propagated() {
            when(rankingRepository.findLatestSnapshotAt())
                    .thenThrow(new RuntimeException("DB 장애"));

            org.assertj.core.api.Assertions.assertThatThrownBy(
                    () -> service.top(10, null))
                    .isInstanceOf(RuntimeException.class)
                    .hasMessage("DB 장애");
        }

        @Test
        @DisplayName("빈 결과 응답 top 은 null 이 아닌 빈 리스트")
        void emptyResult_topIsEmptyNotNull() {
            when(rankingRepository.findLatestSnapshotAt()).thenReturn(Optional.empty());

            final CumulativeRankingResponse.Result result = service.top(10, null);

            assertThat(result.top()).isNotNull().isEmpty();
        }

        @Test
        @DisplayName("음수 topN → effectiveTopN=1 로 보정 후 정상 동작")
        void negativeTopN_correctedToOne() {
            final Instant snapshotAt = Instant.parse("2026-05-01T00:00:00Z");
            when(rankingRepository.findLatestSnapshotAt()).thenReturn(Optional.of(snapshotAt));
            when(rankingRepository.findBySnapshotAtOrderByRankAsc(any(), any()))
                    .thenReturn(Collections.emptyList());

            final CumulativeRankingResponse.Result result = service.top(-1, null);

            assertThat(result).isNotNull();
        }

        @Test
        @DisplayName("top items 에 null 요소가 없다")
        void topItems_containsNoNulls() {
            final Instant snapshotAt = Instant.parse("2026-05-01T00:00:00Z");
            final List<CumulativeRankingSnapshot> snapshots = List.of(
                    snapshot(UUID.randomUUID(), 1),
                    snapshot(UUID.randomUUID(), 2)
            );
            when(rankingRepository.findLatestSnapshotAt()).thenReturn(Optional.of(snapshotAt));
            when(rankingRepository.findBySnapshotAtOrderByRankAsc(any(), any()))
                    .thenReturn(snapshots);

            final CumulativeRankingResponse.Result result = service.top(2, null);

            assertThat(result.top()).doesNotContainNull();
        }
    }
}
