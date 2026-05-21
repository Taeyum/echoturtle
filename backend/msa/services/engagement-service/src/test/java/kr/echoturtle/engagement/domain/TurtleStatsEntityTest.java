package kr.echoturtle.engagement.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * TurtleStats 도메인 엔티티 단위 테스트.
 */
@DisplayName("TurtleStats 도메인 단위 테스트")
class TurtleStatsEntityTest {

    private static TurtleStats newStats() {
        return TurtleStats.builder().userId(UUID.randomUUID()).build();
    }

    // ─── Happy Path ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: 포인트 적립 및 레벨업")
    class HappyPath {

        @Test
        @DisplayName("생성 직후 level=1, exp=0, totalPickups=0, totalPoints=0 이다")
        void create_initialValues_correct() {
            final TurtleStats stats = newStats();
            assertThat(stats.getLevel()).isEqualTo(1);
            assertThat(stats.getExp()).isEqualTo(0);
            assertThat(stats.getTotalPickups()).isEqualTo(0);
            assertThat(stats.getTotalPoints()).isEqualTo(0);
        }

        @Test
        @DisplayName("addPoints — 포인트가 totalPoints 에 누적된다")
        void addPoints_accumulatesTotalPoints() {
            final TurtleStats stats = newStats();
            stats.addPoints(50);
            assertThat(stats.getTotalPoints()).isEqualTo(50);
            assertThat(stats.getExp()).isEqualTo(50);
        }

        @Test
        @DisplayName("addPoints — 100 포인트 적립 시 레벨 2로 업그레이드된다")
        void addPoints_100points_levelsUp() {
            final TurtleStats stats = newStats();
            stats.addPoints(100);
            assertThat(stats.getLevel()).isEqualTo(2);
            assertThat(stats.getExp()).isEqualTo(0);
        }

        @Test
        @DisplayName("addPoints — 레벨업 초과분이 다음 레벨 exp 로 이월된다")
        void addPoints_overflow_carriedOver() {
            final TurtleStats stats = newStats();
            stats.addPoints(150);
            // 150 적립: 레벨 1→2 (100 소비, 50 이월). 레벨 2 임계값 = 200
            assertThat(stats.getLevel()).isEqualTo(2);
            assertThat(stats.getExp()).isEqualTo(50);
        }

        @Test
        @DisplayName("incrementPickup — totalPickups 가 1 증가한다")
        void incrementPickup_increasesByOne() {
            final TurtleStats stats = newStats();
            stats.incrementPickup();
            stats.incrementPickup();
            assertThat(stats.getTotalPickups()).isEqualTo(2);
        }
    }

    // ─── Edge Cases ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 경계 조건")
    class EdgeCases {

        @Test
        @DisplayName("addPoints — 0 포인트는 무시된다")
        void addPoints_zero_ignored() {
            final TurtleStats stats = newStats();
            stats.addPoints(0);
            assertThat(stats.getTotalPoints()).isEqualTo(0);
        }

        @Test
        @DisplayName("addPoints — 음수 포인트는 무시된다")
        void addPoints_negative_ignored() {
            final TurtleStats stats = newStats();
            stats.addPoints(-10);
            assertThat(stats.getTotalPoints()).isEqualTo(0);
        }

        @Test
        @DisplayName("addPoints — 레벨 2 임계값 정확히 200 포인트 적립 시 레벨 3이 된다")
        void addPoints_exactLevelThreshold_levelsUp() {
            final TurtleStats stats = newStats();
            stats.addPoints(100); // 레벨 2
            stats.addPoints(200); // 레벨 3 (200 소비)
            assertThat(stats.getLevel()).isEqualTo(3);
            assertThat(stats.getExp()).isEqualTo(0);
        }
    }

    // ─── Negative Tests ────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: 불변 조건 보호")
    class NegativeTests {

        @Test
        @DisplayName("addPoints — 대량 음수(-Integer.MAX_VALUE) 입력 시 totalPoints 가 감소하지 않는다")
        void addPoints_largeNegative_doesNotDecreaseTotalPoints() {
            // given
            final TurtleStats stats = newStats();
            stats.addPoints(100);
            final int before = stats.getTotalPoints();

            // when
            stats.addPoints(-Integer.MAX_VALUE);

            // then — 음수는 무시되어 totalPoints 가 그대로여야 한다
            assertThat(stats.getTotalPoints()).isEqualTo(before);
        }

        @Test
        @DisplayName("addPoints — 순차 적립 후 totalPoints 는 단조 증가한다")
        void addPoints_sequential_isMonotonicallyIncreasing() {
            // given
            final TurtleStats stats = newStats();
            int prev = stats.getTotalPoints();

            // when & then — 각 호출 후 totalPoints 가 이전보다 크거나 같아야 한다
            for (final int pts : new int[]{10, 0, -5, 50, 100}) {
                stats.addPoints(pts);
                assertThat(stats.getTotalPoints()).isGreaterThanOrEqualTo(prev);
                prev = stats.getTotalPoints();
            }
        }

        @Test
        @DisplayName("초기 level 은 1 이며 어떠한 연산도 1 미만으로 떨어뜨리지 않는다")
        void level_neverBelowOne_afterNegativePoints() {
            // given
            final TurtleStats stats = newStats();

            // when
            stats.addPoints(-9999);

            // then
            assertThat(stats.getLevel()).isGreaterThanOrEqualTo(1);
        }

        @Test
        @DisplayName("incrementPickup — N 번 연속 호출 후 totalPickups 가 정확히 N 이다")
        void incrementPickup_nTimes_exactlyN() {
            // given
            final TurtleStats stats = newStats();
            final int n = 7;

            // when
            for (int i = 0; i < n; i++) {
                stats.incrementPickup();
            }

            // then
            assertThat(stats.getTotalPickups()).isEqualTo(n);
        }
    }
}
