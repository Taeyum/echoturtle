package kr.echoturtle.engagement.integration;

import kr.echoturtle.common.security.UserPrincipal;
import kr.echoturtle.engagement.api.RankingController;
import kr.echoturtle.engagement.application.CumulativeRankingService;
import kr.echoturtle.engagement.application.dto.CumulativeRankingResponse;
import kr.echoturtle.engagement.application.port.UserLookupPort;
import kr.echoturtle.engagement.domain.CumulativeRankingSnapshot;
import kr.echoturtle.engagement.infrastructure.persistence.CumulativeRankingSnapshotRepository;
import kr.echoturtle.engagement.infrastructure.persistence.TurtleStatsRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link RankingController} fixture seed 기반 통합 테스트.
 *
 * <p>{@code GET /api/v1/rankings/cumulative} 가 실제 DB 스냅샷 데이터로 올바른 랭킹 순위·점수를
 * 내림차순 정렬하여 반환하는지 검증한다. user-service 닉네임 조회는 stub 으로 대체하여
 * 외부 서비스 없이 랭킹 집계 로직만 격리하여 검증한다.</p>
 *
 * <p>테스트 간 데이터 격리는 {@link BeforeEach} 에서 스냅샷을 전량 삭제하여 보장한다.</p>
 *
 * @since 2026-05-19
 */
@Tag("integration")
@DisplayName("RankingController 통합 테스트")
class RankingControllerIntegrationTest extends EngagementIntegrationTestBase {

    /**
     * user-service 없이 닉네임 조회를 UpstreamDown 으로 대체하는 stub 설정.
     *
     * <p>랭킹 집계·정렬 로직 검증에 집중하기 위해 닉네임은 null 로 처리한다.</p>
     */
    @TestConfiguration
    static class StubUserLookupPortConfig {

        /**
         * stub UserLookupPort 빈을 등록한다.
         *
         * @return UpstreamDown 결과를 항상 반환하는 stub port
         */
        @Bean
        @Primary
        UserLookupPort stubUserLookupPort() {
            return userIds -> new UserLookupPort.UserLookupResult.UpstreamDown(
                    new RuntimeException("user-service stub — 통합 테스트 대체"));
        }
    }

    @Autowired
    private RankingController rankingController;

    @Autowired
    private CumulativeRankingService rankingService;

    @Autowired
    private CumulativeRankingSnapshotRepository snapshotRepository;

    @Autowired
    private TurtleStatsRepository turtleStatsRepository;

    private static final LocalDate SNAPSHOT_DATE = LocalDate.of(2026, 5, 19);

    /**
     * 각 테스트 전 스냅샷 데이터를 초기화한다.
     *
     * <p>공유 DB 환경에서 이전 테스트의 스냅샷이 후속 테스트의 size·rank 검증을 오염하지 않도록
     * SNAPSHOT_DATE 기준일의 스냅샷을 전량 삭제한다. {@code refreshDailyCumulativeSnapshot} 은
     * {@code @Transactional} 이 이미 선언되어 있어 서비스 레이어 트랜잭션으로 실행된다.</p>
     */
    @BeforeEach
    void cleanupSnapshots() {
        // 서비스 레이어 @Transactional 메서드를 통해 스냅샷 삭제
        // TurtleStats 가 없으면 삭제 후 종료되므로 데이터 없이 cleanup 용으로 활용 가능
        this.rankingService.refreshDailyCumulativeSnapshot(SNAPSHOT_DATE);
        this.turtleStatsRepository.deleteAll();
    }

    // ─── Happy Path ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: 정상 데이터 조회")
    class HappyPath {

        @Test
        @DisplayName("snapshot 5건 적재 후 size=3 요청 시 상위 3건을 점수 내림차순으로 반환한다")
        void cumulative_5snapshots_returns_top3_descByPoints() {
            // given — 5건 적재 (rank 1~5, points 5/4/3/2/1)
            seedSnapshots(SNAPSHOT_DATE, 5);

            // when
            final CumulativeRankingResponse resp =
                    RankingControllerIntegrationTest.this.rankingController.cumulative(
                            null, SNAPSHOT_DATE, 3);

            // then — 3건, 점수 내림차순
            assertThat(resp.entries()).hasSize(3);
            assertThat(resp.entries().get(0).points()).isEqualTo(5);
            assertThat(resp.entries().get(1).points()).isEqualTo(4);
            assertThat(resp.entries().get(2).points()).isEqualTo(3);
        }

        @Test
        @DisplayName("viewer 가 4등일 때 myEntry.rank=4 를 반환한다")
        void cumulative_viewerAt4th_myEntryRankIs4() {
            // given — 5건 적재, viewerUserId 는 rank=4(points=2)
            final UUID viewerUserId = UUID.randomUUID();
            seedSnapshotsWithSpecificUser(SNAPSHOT_DATE, 5, viewerUserId, 4, 2);

            // when
            final CumulativeRankingResponse resp =
                    RankingControllerIntegrationTest.this.rankingController.cumulative(
                            mockPrincipal(viewerUserId), SNAPSHOT_DATE, 5);

            // then — myEntry 존재, rank=4
            assertThat(resp.myEntry()).isNotNull();
            assertThat(resp.myEntry().userId()).isEqualTo(viewerUserId);
            assertThat(resp.myEntry().rank()).isEqualTo(4);
        }

        @Test
        @DisplayName("size=5 요청 시 적재된 5건 전부를 반환한다")
        void cumulative_5snapshots_size5_returnsAll5() {
            // given
            seedSnapshots(SNAPSHOT_DATE, 5);

            // when
            final CumulativeRankingResponse resp =
                    RankingControllerIntegrationTest.this.rankingController.cumulative(
                            null, SNAPSHOT_DATE, 5);

            // then
            assertThat(resp.entries()).hasSize(5);
            assertThat(resp.snapshotDate()).isEqualTo(SNAPSHOT_DATE);
        }
    }

    // ─── Edge Case ─────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 경계 시나리오")
    class EdgeCase {

        @Test
        @DisplayName("snapshot 0건 일 때 빈 entries + null myEntry 를 반환한다")
        void cumulative_noSnapshots_returnsEmptyEntriesAndNullMyEntry() {
            // given — 스냅샷 없음 (BeforeEach 에서 삭제 완료)

            // when
            final CumulativeRankingResponse resp =
                    RankingControllerIntegrationTest.this.rankingController.cumulative(
                            mockPrincipal(UUID.randomUUID()), SNAPSHOT_DATE, 20);

            // then
            assertThat(resp.entries()).isEmpty();
            assertThat(resp.myEntry()).isNull();
        }

        @Test
        @DisplayName("viewer 가 스냅샷에 없을 때 myEntry=null 을 반환한다")
        void cumulative_viewerNotInSnapshot_myEntryIsNull() {
            // given — 5건 적재, viewerUserId 는 포함되지 않음
            seedSnapshots(SNAPSHOT_DATE, 5);
            final UUID outsideViewer = UUID.randomUUID();

            // when
            final CumulativeRankingResponse resp =
                    RankingControllerIntegrationTest.this.rankingController.cumulative(
                            mockPrincipal(outsideViewer), SNAPSHOT_DATE, 5);

            // then
            assertThat(resp.myEntry()).isNull();
            assertThat(resp.entries()).hasSize(5);
        }

        @Test
        @DisplayName("비인증 요청 시 entries 를 반환하고 myEntry=null 이다")
        void cumulative_noAuth_returnsEntriesAndNullMyEntry() {
            // given
            seedSnapshots(SNAPSHOT_DATE, 3);

            // when
            final CumulativeRankingResponse resp =
                    RankingControllerIntegrationTest.this.rankingController.cumulative(
                            null, SNAPSHOT_DATE, 10);

            // then
            assertThat(resp.entries()).hasSize(3);
            assertThat(resp.myEntry()).isNull();
        }
    }

    // ─── Negative ──────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: 오류 시나리오")
    class NegativeCase {

        @Test
        @DisplayName("size 가 실제 snapshot 건수보다 크면 존재하는 건수만 반환한다")
        void cumulative_sizeLargerThanActual_returnsOnlyActual() {
            // given — 3건 적재
            seedSnapshots(SNAPSHOT_DATE, 3);

            // when — size=10 요청
            final CumulativeRankingResponse resp =
                    RankingControllerIntegrationTest.this.rankingController.cumulative(
                            null, SNAPSHOT_DATE, 10);

            // then — 요청 size 가 크더라도 실제 3건만 반환
            assertThat(resp.entries()).hasSize(3);
        }

        @Test
        @DisplayName("다른 userId 의 snapshot 만 적재된 상태에서 특정 viewer 의 myEntry 는 null 이다")
        void cumulative_differentUsersOnly_viewerMyEntryNull() {
            // given — viewer 와 다른 userId 의 snapshot 적재
            seedSnapshots(SNAPSHOT_DATE, 5);

            // when
            final UUID unrelatedViewer = UUID.randomUUID();
            final CumulativeRankingResponse resp =
                    RankingControllerIntegrationTest.this.rankingController.cumulative(
                            mockPrincipal(unrelatedViewer), SNAPSHOT_DATE, 5);

            // then
            assertThat(resp.myEntry()).isNull();
        }
    }

    // ─── 헬퍼 ─────────────────────────────────────────────────────────────────────

    /**
     * rank 1~count, points count/count-1/.../1 의 스냅샷을 적재한다.
     *
     * @param snapshotDate 스냅샷 기준일
     * @param count        적재 건수
     */
    private void seedSnapshots(final LocalDate snapshotDate, final int count) {
        for (int i = 0; i < count; i++) {
            final CumulativeRankingSnapshot snapshot = CumulativeRankingSnapshot.builder()
                    .snapshotDate(snapshotDate)
                    .userId(UUID.randomUUID())
                    .rank(i + 1)
                    .points(count - i)
                    .build();
            this.snapshotRepository.save(snapshot);
        }
    }

    /**
     * 지정 userId 를 특정 rank/points 로 포함하는 스냅샷을 적재한다.
     *
     * <p>viewerRank 위치에 viewerUserId 를 삽입하고 나머지 rank 는 임의 userId 로 채운다.</p>
     *
     * @param snapshotDate 스냅샷 기준일
     * @param total        전체 적재 건수
     * @param viewerUserId 포함할 사용자 ID
     * @param viewerRank   viewer 의 순위
     * @param viewerPoints viewer 의 포인트
     */
    private void seedSnapshotsWithSpecificUser(
            final LocalDate snapshotDate,
            final int total,
            final UUID viewerUserId,
            final int viewerRank,
            final int viewerPoints) {
        for (int i = 1; i <= total; i++) {
            final UUID userId = (i == viewerRank) ? viewerUserId : UUID.randomUUID();
            final int points = (i == viewerRank) ? viewerPoints : (total - i + 10);
            final CumulativeRankingSnapshot snapshot = CumulativeRankingSnapshot.builder()
                    .snapshotDate(snapshotDate)
                    .userId(userId)
                    .rank(i)
                    .points(points)
                    .build();
            this.snapshotRepository.save(snapshot);
        }
    }

    /**
     * 테스트용 {@link UserPrincipal} mock 을 생성한다.
     *
     * @param userId 사용자 ID
     * @return UserPrincipal 인스턴스
     */
    private static UserPrincipal mockPrincipal(final UUID userId) {
        return new UserPrincipal(userId, "USER", "REGISTERED", null);
    }
}
