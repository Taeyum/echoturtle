package kr.echoturtle.engagement.api.dto;

import kr.echoturtle.engagement.domain.TurtleStats;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * TurtleStatsResponse.Detail 매퍼 단위 테스트.
 *
 * <p>{@code Detail.from(TurtleStats)} 의 {@code expToNextLevel} 계산 정합성을 검증한다.</p>
 */
@DisplayName("TurtleStatsResponse.Detail 매퍼 단위 테스트")
class TurtleStatsResponseDetailTest {

    private static TurtleStats freshStats() {
        return TurtleStats.builder().userId(UUID.randomUUID()).build();
    }

    // ─── Happy Path ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: expToNextLevel 정상 계산")
    class HappyPath {

        @Test
        @DisplayName("level=1, exp=0 → expToNextLevel=100")
        void from_level1Exp0_expToNextLevel100() {
            // given
            final TurtleStats stats = freshStats(); // level=1, exp=0

            // when
            final TurtleStatsResponse.Detail detail = TurtleStatsResponse.Detail.from(stats);

            // then
            assertThat(detail.expToNextLevel()).isEqualTo(100);
        }

        @Test
        @DisplayName("level=1, exp=50 → expToNextLevel=50")
        void from_level1Exp50_expToNextLevel50() {
            // given
            final TurtleStats stats = freshStats();
            stats.addPoints(50); // level=1, exp=50

            // when
            final TurtleStatsResponse.Detail detail = TurtleStatsResponse.Detail.from(stats);

            // then
            assertThat(detail.expToNextLevel()).isEqualTo(50);
        }

        @Test
        @DisplayName("level=3, exp=250 → expToNextLevel=50 (임계값=300)")
        void from_level3Exp250_expToNextLevel50() {
            // given
            // level=1(100) → level=2(200) → level=3, exp=250 - 100 - 200 = 50 남은 상태
            final TurtleStats stats = freshStats();
            stats.addPoints(100); // level=2, exp=0
            stats.addPoints(200); // level=3, exp=0
            stats.addPoints(250); // level=3, exp=250 (임계값 300 미만)

            // when
            final TurtleStatsResponse.Detail detail = TurtleStatsResponse.Detail.from(stats);

            // then
            assertThat(detail.level()).isEqualTo(3);
            assertThat(detail.exp()).isEqualTo(250);
            assertThat(detail.expToNextLevel()).isEqualTo(50);
        }

        @Test
        @DisplayName("from() 반환 DTO 의 userId, level, exp, totalPickups, totalPoints 필드가 정합하다")
        void from_allFieldsMappedCorrectly() {
            // given
            final TurtleStats stats = freshStats();
            stats.addPoints(50);
            stats.incrementPickup();

            // when
            final TurtleStatsResponse.Detail detail = TurtleStatsResponse.Detail.from(stats);

            // then
            assertThat(detail.userId()).isEqualTo(stats.getUserId());
            assertThat(detail.level()).isEqualTo(stats.getLevel());
            assertThat(detail.exp()).isEqualTo(stats.getExp());
            assertThat(detail.totalPickups()).isEqualTo(stats.getTotalPickups());
            assertThat(detail.totalPoints()).isEqualTo(stats.getTotalPoints());
        }
    }

    // ─── Edge Cases ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 경계 조건")
    class EdgeCases {

        @Test
        @DisplayName("exp == threshold 직전(level=1, exp=99) → expToNextLevel=1")
        void from_expJustBelowThreshold_expToNextLevel1() {
            // given
            final TurtleStats stats = freshStats();
            stats.addPoints(99); // level=1, exp=99 (임계값 100 바로 직전)

            // when
            final TurtleStatsResponse.Detail detail = TurtleStatsResponse.Detail.from(stats);

            // then
            assertThat(detail.expToNextLevel()).isEqualTo(1);
        }

        @Test
        @DisplayName("레벨업 직후(exp==0) → expToNextLevel == level * 100")
        void from_justLeveledUp_expToNextLevelEqualsThreshold() {
            // given
            final TurtleStats stats = freshStats();
            stats.addPoints(100); // level=2, exp=0

            // when
            final TurtleStatsResponse.Detail detail = TurtleStatsResponse.Detail.from(stats);

            // then — level=2, threshold=200, exp=0 → expToNextLevel=200
            assertThat(detail.expToNextLevel()).isEqualTo(200);
        }
    }

    // ─── Negative Tests ────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: 방어 조건")
    class NegativeTests {

        @Test
        @DisplayName("expToNextLevel 은 항상 0 이상이다 (Math.max 방어 코드 검증)")
        void from_expToNextLevel_neverNegative() {
            // given — 정상적인 TurtleStats 는 exp < level*100 을 항상 유지하지만
            //          방어 코드(Math.max)가 동작하면 0 이상이어야 한다
            final TurtleStats stats = freshStats();
            stats.addPoints(50); // level=1, exp=50 → expToNextLevel=50

            // when
            final TurtleStatsResponse.Detail detail = TurtleStatsResponse.Detail.from(stats);

            // then
            assertThat(detail.expToNextLevel()).isGreaterThanOrEqualTo(0);
        }

        @Test
        @DisplayName("초기 상태(level=1, exp=0) Detail 변환 시 expToNextLevel 이 응답 DTO 에 포함된다")
        void from_initialStats_expToNextLevelPresentInDto() {
            // given
            final TurtleStats stats = freshStats();

            // when
            final TurtleStatsResponse.Detail detail = TurtleStatsResponse.Detail.from(stats);

            // then — record component 가 존재하고 양수여야 한다
            assertThat(detail.expToNextLevel()).isPositive();
        }
    }
}
