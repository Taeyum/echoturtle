package kr.echoturtle.engagement.application.policy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * PointPolicy 단위 테스트 — 포인트 정책의 boundary 와 reward 계산식을 검증한다.
 */
@DisplayName("PointPolicy 단위 테스트")
class PointPolicyTest {

    private final PointPolicy pointPolicy = new PointPolicy();

    @Nested
    @DisplayName("단순 정책 상수")
    class SimpleRewards {

        @Test
        @DisplayName("participationApplyReward — 5 반환")
        void participationApplyReward_returns5() {
            assertThat(pointPolicy.participationApplyReward()).isEqualTo(5);
        }

        @Test
        @DisplayName("participationVerifyReward — 20 반환")
        void participationVerifyReward_returns20() {
            assertThat(pointPolicy.participationVerifyReward()).isEqualTo(20);
        }
    }

    @Nested
    @DisplayName("calculateCitizenHostBonus — 시민 클린업 주최자 보너스")
    class CitizenHostBonus {

        @ParameterizedTest(name = "verifiedCount={0} → 0점 skip")
        @CsvSource({"0", "1", "5", "9"})
        @DisplayName("verifiedCount 10명 미만 → 0 반환 (보상 skip)")
        void belowThreshold_returnsZero(final int verifiedCount) {
            assertThat(pointPolicy.calculateCitizenHostBonus(verifiedCount)).isZero();
        }

        @ParameterizedTest(name = "verifiedCount={0} → {1}점 지급")
        @CsvSource({
                "10, 30",
                "11, 31",
                "20, 40",
                "50, 70",
                "100, 120"
        })
        @DisplayName("verifiedCount 10명 이상 → 20 + verifiedCount 반환")
        void atOrAboveThreshold_returnsTwentyPlusCount(final int verifiedCount, final int expected) {
            assertThat(pointPolicy.calculateCitizenHostBonus(verifiedCount)).isEqualTo(expected);
        }

        @Test
        @DisplayName("boundary 직전 9 → 0, 직후 10 → 30 (경계값 분석)")
        void exactBoundary() {
            assertThat(pointPolicy.calculateCitizenHostBonus(9)).isZero();
            assertThat(pointPolicy.calculateCitizenHostBonus(10)).isEqualTo(30);
        }
    }
}
