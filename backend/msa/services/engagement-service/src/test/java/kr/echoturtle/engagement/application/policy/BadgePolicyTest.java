package kr.echoturtle.engagement.application.policy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * BadgePolicy 단위 테스트 — 17 룰 boundary 검증.
 *
 * <p>각 축의 경계값(임계값 직전 / 임계값 도달)과 복수 달성 케이스를 검증한다.</p>
 */
@DisplayName("BadgePolicy 단위 테스트")
class BadgePolicyTest {

    private final BadgePolicy badgePolicy = new BadgePolicy();

    /** 모든 축이 0인 기본 스냅샷을 반환한다. */
    private static BadgeProgressSnapshot zero() {
        return new BadgeProgressSnapshot(0, 0L, 0L, 0, 0L);
    }

    // ─── 참여 신청 축 ────────────────────────────────────────────────────

    @Nested
    @DisplayName("participationAppliedCount 축")
    class ParticipationApplied {

        @Test
        @DisplayName("참여 신청 1회 → FIRST_PARTICIPATION 포함")
        void applied_1_firstParticipation() {
            final BadgeProgressSnapshot snapshot =
                    new BadgeProgressSnapshot(0, 1L, 0L, 0, 0L);

            final List<String> result = badgePolicy.evaluateBadgesToAward(snapshot);

            assertThat(result).contains("FIRST_PARTICIPATION");
        }

        @Test
        @DisplayName("참여 신청 0회 → FIRST_PARTICIPATION 미포함")
        void applied_0_noFirstParticipation() {
            final List<String> result = badgePolicy.evaluateBadgesToAward(zero());

            assertThat(result).doesNotContain("FIRST_PARTICIPATION");
        }
    }

    // ─── QR 인증 횟수 축 ─────────────────────────────────────────────────

    @Nested
    @DisplayName("participationVerifiedCount 축")
    class ParticipationVerified {

        @Test
        @DisplayName("QR 인증 1회 → FIRST_VERIFICATION 포함")
        void verified_1_firstVerification() {
            final BadgeProgressSnapshot snapshot =
                    new BadgeProgressSnapshot(0, 0L, 1L, 0, 0L);

            assertThat(badgePolicy.evaluateBadgesToAward(snapshot))
                    .contains("FIRST_VERIFICATION")
                    .doesNotContain("STEADY_HANDS");
        }

        @Test
        @DisplayName("QR 인증 10회 → FIRST_VERIFICATION + STEADY_HANDS 포함")
        void verified_10_steadyHands() {
            final BadgeProgressSnapshot snapshot =
                    new BadgeProgressSnapshot(0, 0L, 10L, 0, 0L);

            assertThat(badgePolicy.evaluateBadgesToAward(snapshot))
                    .contains("FIRST_VERIFICATION", "STEADY_HANDS")
                    .doesNotContain("FIELD_MASTER");
        }

        @Test
        @DisplayName("QR 인증 30회 → FIELD_MASTER 포함")
        void verified_30_fieldMaster() {
            final BadgeProgressSnapshot snapshot =
                    new BadgeProgressSnapshot(0, 0L, 30L, 0, 0L);

            assertThat(badgePolicy.evaluateBadgesToAward(snapshot))
                    .contains("FIELD_MASTER")
                    .doesNotContain("CLEANUP_EXPERT");
        }

        @Test
        @DisplayName("QR 인증 50회 → CLEANUP_EXPERT 포함")
        void verified_50_cleanupExpert() {
            final BadgeProgressSnapshot snapshot =
                    new BadgeProgressSnapshot(0, 0L, 50L, 0, 0L);

            assertThat(badgePolicy.evaluateBadgesToAward(snapshot))
                    .contains("FIRST_VERIFICATION", "STEADY_HANDS", "FIELD_MASTER", "CLEANUP_EXPERT");
        }

        @Test
        @DisplayName("QR 인증 9회 → STEADY_HANDS 미포함 (경계 직전)")
        void verified_9_noSteadyHands() {
            final BadgeProgressSnapshot snapshot =
                    new BadgeProgressSnapshot(0, 0L, 9L, 0, 0L);

            assertThat(badgePolicy.evaluateBadgesToAward(snapshot))
                    .contains("FIRST_VERIFICATION")
                    .doesNotContain("STEADY_HANDS");
        }
    }

    // ─── 연속 인증 일수 축 ────────────────────────────────────────────────

    @Nested
    @DisplayName("maxVerifiedStreakDays 축")
    class StreakDays {

        @Test
        @DisplayName("연속 3일 → FIRST_RUNNER 포함")
        void streak_3_firstRunner() {
            final BadgeProgressSnapshot snapshot =
                    new BadgeProgressSnapshot(0, 0L, 0L, 3, 0L);

            assertThat(badgePolicy.evaluateBadgesToAward(snapshot))
                    .contains("FIRST_RUNNER")
                    .doesNotContain("POWER_OF_CONSISTENCY");
        }

        @Test
        @DisplayName("연속 7일 → POWER_OF_CONSISTENCY 포함")
        void streak_7_powerOfConsistency() {
            final BadgeProgressSnapshot snapshot =
                    new BadgeProgressSnapshot(0, 0L, 0L, 7, 0L);

            assertThat(badgePolicy.evaluateBadgesToAward(snapshot))
                    .contains("FIRST_RUNNER", "POWER_OF_CONSISTENCY")
                    .doesNotContain("SEA_GUARDIAN");
        }

        @Test
        @DisplayName("연속 14일 → SEA_GUARDIAN 포함")
        void streak_14_seaGuardian() {
            final BadgeProgressSnapshot snapshot =
                    new BadgeProgressSnapshot(0, 0L, 0L, 14, 0L);

            assertThat(badgePolicy.evaluateBadgesToAward(snapshot))
                    .contains("SEA_GUARDIAN")
                    .doesNotContain("HABIT_COMPLETE");
        }

        @Test
        @DisplayName("연속 30일 → HABIT_COMPLETE 포함")
        void streak_30_habitComplete() {
            final BadgeProgressSnapshot snapshot =
                    new BadgeProgressSnapshot(0, 0L, 0L, 30, 0L);

            assertThat(badgePolicy.evaluateBadgesToAward(snapshot))
                    .contains("FIRST_RUNNER", "POWER_OF_CONSISTENCY", "SEA_GUARDIAN", "HABIT_COMPLETE");
        }

        @Test
        @DisplayName("연속 2일 → FIRST_RUNNER 미포함 (경계 직전)")
        void streak_2_noFirstRunner() {
            final BadgeProgressSnapshot snapshot =
                    new BadgeProgressSnapshot(0, 0L, 0L, 2, 0L);

            assertThat(badgePolicy.evaluateBadgesToAward(snapshot))
                    .doesNotContain("FIRST_RUNNER");
        }
    }

    // ─── 누적 포인트 축 ───────────────────────────────────────────────────

    @Nested
    @DisplayName("totalPoints 축")
    class TotalPoints {

        @Test
        @DisplayName("100포인트 → GROWTH_START 포함")
        void points_100_growthStart() {
            final BadgeProgressSnapshot snapshot =
                    new BadgeProgressSnapshot(100, 0L, 0L, 0, 0L);

            assertThat(badgePolicy.evaluateBadgesToAward(snapshot))
                    .contains("GROWTH_START")
                    .doesNotContain("CLEAN_WAVE");
        }

        @Test
        @DisplayName("300포인트 → CLEAN_WAVE 포함")
        void points_300_cleanWave() {
            final BadgeProgressSnapshot snapshot =
                    new BadgeProgressSnapshot(300, 0L, 0L, 0, 0L);

            assertThat(badgePolicy.evaluateBadgesToAward(snapshot))
                    .contains("GROWTH_START", "CLEAN_WAVE")
                    .doesNotContain("BLUE_TIDE");
        }

        @Test
        @DisplayName("700포인트 → BLUE_TIDE 포함")
        void points_700_blueTide() {
            final BadgeProgressSnapshot snapshot =
                    new BadgeProgressSnapshot(700, 0L, 0L, 0, 0L);

            assertThat(badgePolicy.evaluateBadgesToAward(snapshot))
                    .contains("BLUE_TIDE")
                    .doesNotContain("SEA_PROTECTOR");
        }

        @Test
        @DisplayName("1500포인트 → SEA_PROTECTOR 포함")
        void points_1500_seaProtector() {
            final BadgeProgressSnapshot snapshot =
                    new BadgeProgressSnapshot(1500, 0L, 0L, 0, 0L);

            assertThat(badgePolicy.evaluateBadgesToAward(snapshot))
                    .contains("SEA_PROTECTOR")
                    .doesNotContain("LEGENDARY_TURTLE");
        }

        @Test
        @DisplayName("3000포인트 → LEGENDARY_TURTLE 포함")
        void points_3000_legendaryTurtle() {
            final BadgeProgressSnapshot snapshot =
                    new BadgeProgressSnapshot(3000, 0L, 0L, 0, 0L);

            assertThat(badgePolicy.evaluateBadgesToAward(snapshot))
                    .contains("GROWTH_START", "CLEAN_WAVE", "BLUE_TIDE",
                            "SEA_PROTECTOR", "LEGENDARY_TURTLE");
        }

        @Test
        @DisplayName("99포인트 → GROWTH_START 미포함 (경계 직전)")
        void points_99_noGrowthStart() {
            final BadgeProgressSnapshot snapshot =
                    new BadgeProgressSnapshot(99, 0L, 0L, 0, 0L);

            assertThat(badgePolicy.evaluateBadgesToAward(snapshot))
                    .doesNotContain("GROWTH_START");
        }
    }

    // ─── 주최 보너스 축 ───────────────────────────────────────────────────

    @Nested
    @DisplayName("hostBonusAwardedCount 축")
    class HostBonus {

        @Test
        @DisplayName("주최 보너스 1회 → FIRST_HOST 포함")
        void host_1_firstHost() {
            final BadgeProgressSnapshot snapshot =
                    new BadgeProgressSnapshot(0, 0L, 0L, 0, 1L);

            assertThat(badgePolicy.evaluateBadgesToAward(snapshot))
                    .contains("FIRST_HOST")
                    .doesNotContain("MEETUP_LEADER");
        }

        @Test
        @DisplayName("주최 보너스 3회 → MEETUP_LEADER 포함")
        void host_3_meetupLeader() {
            final BadgeProgressSnapshot snapshot =
                    new BadgeProgressSnapshot(0, 0L, 0L, 0, 3L);

            assertThat(badgePolicy.evaluateBadgesToAward(snapshot))
                    .contains("FIRST_HOST", "MEETUP_LEADER")
                    .doesNotContain("COMMUNITY_MAKER");
        }

        @Test
        @DisplayName("주최 보너스 10회 → COMMUNITY_MAKER 포함")
        void host_10_communityMaker() {
            final BadgeProgressSnapshot snapshot =
                    new BadgeProgressSnapshot(0, 0L, 0L, 0, 10L);

            assertThat(badgePolicy.evaluateBadgesToAward(snapshot))
                    .contains("FIRST_HOST", "MEETUP_LEADER", "COMMUNITY_MAKER");
        }
    }

    // ─── 복수 축 동시 달성 / Edge ─────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 복수 축 동시 달성 및 전체 0 케이스")
    class EdgeCases {

        @Test
        @DisplayName("모든 축 0 → 빈 목록 반환")
        void allZero_returnsEmptyList() {
            assertThat(badgePolicy.evaluateBadgesToAward(zero())).isEmpty();
        }

        @Test
        @DisplayName("모든 축 최대치 → 17 종 코드 모두 포함")
        void allMax_returns17Codes() {
            final BadgeProgressSnapshot snapshot =
                    new BadgeProgressSnapshot(3000, 5L, 50L, 30, 10L);

            final List<String> result = badgePolicy.evaluateBadgesToAward(snapshot);

            assertThat(result).containsExactlyInAnyOrder(
                    "FIRST_PARTICIPATION",
                    "FIRST_VERIFICATION", "STEADY_HANDS", "FIELD_MASTER", "CLEANUP_EXPERT",
                    "FIRST_RUNNER", "POWER_OF_CONSISTENCY", "SEA_GUARDIAN", "HABIT_COMPLETE",
                    "GROWTH_START", "CLEAN_WAVE", "BLUE_TIDE", "SEA_PROTECTOR", "LEGENDARY_TURTLE",
                    "FIRST_HOST", "MEETUP_LEADER", "COMMUNITY_MAKER"
            );
        }

        @Test
        @DisplayName("포인트 축만 달성 시 포인트 뱃지만 반환된다")
        void onlyPointsAxis_returnsOnlyPointBadges() {
            final BadgeProgressSnapshot snapshot =
                    new BadgeProgressSnapshot(500, 0L, 0L, 0, 0L);

            final List<String> result = badgePolicy.evaluateBadgesToAward(snapshot);

            assertThat(result).containsExactlyInAnyOrder("GROWTH_START", "CLEAN_WAVE");
            assertThat(result).doesNotContain("FIRST_PARTICIPATION", "FIRST_RUNNER", "FIRST_HOST");
        }
    }
}
