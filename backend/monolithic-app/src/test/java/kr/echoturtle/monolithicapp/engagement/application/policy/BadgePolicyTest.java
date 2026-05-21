package kr.echoturtle.monolithicapp.engagement.application.policy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class BadgePolicyTest {

    private final BadgePolicy badgePolicy = new BadgePolicy();

    @Test
    @DisplayName("행동형과 지속성형 배지를 함께 판정한다")
    void evaluateBadgesToAward_returnsActionAndConsistencyBadges() {
        final BadgeProgressSnapshot snapshot = new BadgeProgressSnapshot(0, 1, 30, 7, 0);

        final List<String> codes = this.badgePolicy.evaluateBadgesToAward(snapshot);

        assertThat(codes).contains(
                "FIRST_PARTICIPATION",
                "FIRST_VERIFICATION",
                "STEADY_HANDS",
                "FIELD_MASTER",
                "FIRST_RUNNER",
                "POWER_OF_CONSISTENCY"
        );
        assertThat(codes).doesNotContain("CLEANUP_EXPERT", "SEA_GUARDIAN", "HABIT_COMPLETE");
    }

    @Test
    @DisplayName("기여도형 배지를 누적 포인트 기준으로 판정한다")
    void evaluateBadgesToAward_returnsContributionBadges() {
        final BadgeProgressSnapshot snapshot = new BadgeProgressSnapshot(1500, 0, 0, 0, 0);

        final List<String> codes = this.badgePolicy.evaluateBadgesToAward(snapshot);

        assertThat(codes).contains(
                "GROWTH_START",
                "CLEAN_WAVE",
                "BLUE_TIDE",
                "SEA_PROTECTOR"
        );
        assertThat(codes).doesNotContain("LEGENDARY_TURTLE");
    }

    @Test
    @DisplayName("주최형 배지를 주최 보너스 횟수 기준으로 판정한다")
    void evaluateBadgesToAward_returnsHostBadges() {
        final BadgeProgressSnapshot snapshot = new BadgeProgressSnapshot(0, 0, 0, 0, 3);

        final List<String> codes = this.badgePolicy.evaluateBadgesToAward(snapshot);

        assertThat(codes).contains("FIRST_HOST", "MEETUP_LEADER");
        assertThat(codes).doesNotContain("COMMUNITY_MAKER");
    }
}
