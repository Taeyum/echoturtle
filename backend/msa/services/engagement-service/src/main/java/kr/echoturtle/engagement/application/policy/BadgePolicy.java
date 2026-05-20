package kr.echoturtle.engagement.application.policy;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 뱃지 수여 정책 — 활동 횟수/포인트 스냅샷 기반 뱃지 코드 목록을 반환한다.
 *
 * <h3>17 룰 일람</h3>
 * <table>
 *   <caption>축별 임계값 및 뱃지 코드</caption>
 *   <tr><th>축</th><th>임계값</th><th>코드</th></tr>
 *   <tr><td>participationAppliedCount</td><td>≥1</td><td>FIRST_PARTICIPATION</td></tr>
 *   <tr><td rowspan="4">participationVerifiedCount</td><td>≥1</td><td>FIRST_VERIFICATION</td></tr>
 *   <tr><td>≥10</td><td>STEADY_HANDS</td></tr>
 *   <tr><td>≥30</td><td>FIELD_MASTER</td></tr>
 *   <tr><td>≥50</td><td>CLEANUP_EXPERT</td></tr>
 *   <tr><td rowspan="4">maxVerifiedStreakDays</td><td>≥3</td><td>FIRST_RUNNER</td></tr>
 *   <tr><td>≥7</td><td>POWER_OF_CONSISTENCY</td></tr>
 *   <tr><td>≥14</td><td>SEA_GUARDIAN</td></tr>
 *   <tr><td>≥30</td><td>HABIT_COMPLETE</td></tr>
 *   <tr><td rowspan="5">totalPoints</td><td>≥100</td><td>GROWTH_START</td></tr>
 *   <tr><td>≥300</td><td>CLEAN_WAVE</td></tr>
 *   <tr><td>≥700</td><td>BLUE_TIDE</td></tr>
 *   <tr><td>≥1500</td><td>SEA_PROTECTOR</td></tr>
 *   <tr><td>≥3000</td><td>LEGENDARY_TURTLE</td></tr>
 *   <tr><td rowspan="3">hostBonusAwardedCount</td><td>≥1</td><td>FIRST_HOST</td></tr>
 *   <tr><td>≥3</td><td>MEETUP_LEADER</td></tr>
 *   <tr><td>≥10</td><td>COMMUNITY_MAKER</td></tr>
 * </table>
 *
 * <p>Idempotent 설계: 반환된 코드가 이미 보유한 뱃지인지 여부는 호출자가 판단한다.
 * 본 컴포넌트는 임계값 충족 여부만 평가한다.</p>
 *
 * @since 2026-05-20
 */
@Component
public class BadgePolicy {

    /**
     * 사용자 진행 상태에 따라 수여 대상 뱃지 코드 목록을 반환한다.
     *
     * <p>이미 보유한 뱃지 여부는 호출자가 판단한다 (Idempotent 보장).
     * 복수 축에서 동시에 임계값을 넘으면 해당 코드가 모두 포함된다.</p>
     *
     * @param snapshot 사용자 진행 상태 스냅샷
     * @return 수여 기준을 충족한 뱃지 코드 목록 (없으면 빈 리스트)
     * @since 2026-05-20
     */
    public List<String> evaluateBadgesToAward(final BadgeProgressSnapshot snapshot) {
        final List<String> codes = new ArrayList<>();

        // 참여 신청 축
        if (snapshot.participationAppliedCount() >= 1) {
            codes.add("FIRST_PARTICIPATION");
        }

        // QR 인증 횟수 축
        if (snapshot.participationVerifiedCount() >= 1) {
            codes.add("FIRST_VERIFICATION");
        }
        if (snapshot.participationVerifiedCount() >= 10) {
            codes.add("STEADY_HANDS");
        }
        if (snapshot.participationVerifiedCount() >= 30) {
            codes.add("FIELD_MASTER");
        }
        if (snapshot.participationVerifiedCount() >= 50) {
            codes.add("CLEANUP_EXPERT");
        }

        // 연속 인증 일수 축
        if (snapshot.maxVerifiedStreakDays() >= 3) {
            codes.add("FIRST_RUNNER");
        }
        if (snapshot.maxVerifiedStreakDays() >= 7) {
            codes.add("POWER_OF_CONSISTENCY");
        }
        if (snapshot.maxVerifiedStreakDays() >= 14) {
            codes.add("SEA_GUARDIAN");
        }
        if (snapshot.maxVerifiedStreakDays() >= 30) {
            codes.add("HABIT_COMPLETE");
        }

        // 누적 포인트 축
        if (snapshot.totalPoints() >= 100) {
            codes.add("GROWTH_START");
        }
        if (snapshot.totalPoints() >= 300) {
            codes.add("CLEAN_WAVE");
        }
        if (snapshot.totalPoints() >= 700) {
            codes.add("BLUE_TIDE");
        }
        if (snapshot.totalPoints() >= 1500) {
            codes.add("SEA_PROTECTOR");
        }
        if (snapshot.totalPoints() >= 3000) {
            codes.add("LEGENDARY_TURTLE");
        }

        // 주최 보너스 축
        if (snapshot.hostBonusAwardedCount() >= 1) {
            codes.add("FIRST_HOST");
        }
        if (snapshot.hostBonusAwardedCount() >= 3) {
            codes.add("MEETUP_LEADER");
        }
        if (snapshot.hostBonusAwardedCount() >= 10) {
            codes.add("COMMUNITY_MAKER");
        }

        return codes;
    }
}
