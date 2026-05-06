package kr.echoturtle.monolithicapp.engagement.application.policy;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 뱃지 수여 정책 — 활동 횟수/포인트 스냅샷 기반 뱃지 코드 목록을 반환한다.
 *
 * <p>행동형 뱃지 코드:</p>
 * <ul>
 *   <li>참여 신청 1회 이상 → FIRST_PARTICIPATION</li>
 *   <li>QR 인증 1회 이상 → FIRST_VERIFICATION</li>
 *   <li>QR 인증 10회 이상 → STEADY_HANDS</li>
 *   <li>QR 인증 30회 이상 → FIELD_MASTER</li>
 *   <li>QR 인증 50회 이상 → CLEANUP_EXPERT</li>
 *   <li>QR 인증 3일 연속 → FIRST_RUNNER</li>
 *   <li>QR 인증 7일 연속 → POWER_OF_CONSISTENCY</li>
 *   <li>QR 인증 14일 연속 → SEA_GUARDIAN</li>
 *   <li>QR 인증 30일 연속 → HABIT_COMPLETE</li>
 *   <li>누적 100포인트 이상 → GROWTH_START</li>
 *   <li>누적 300포인트 이상 → CLEAN_WAVE</li>
 *   <li>누적 700포인트 이상 → BLUE_TIDE</li>
 *   <li>누적 1500포인트 이상 → SEA_PROTECTOR</li>
 *   <li>누적 3000포인트 이상 → LEGENDARY_TURTLE</li>
 *   <li>주최 보너스 1회 이상 → FIRST_HOST</li>
 *   <li>주최 보너스 3회 이상 → MEETUP_LEADER</li>
 *   <li>주최 보너스 10회 이상 → COMMUNITY_MAKER</li>
 * </ul>
 *
 * <p>반환된 코드는 {@code engagement_badge.code}와 매핑된다.
 * Idempotent 설계: 호출자가
 * {@link kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.UserBadgeRepository#existsByUserIdAndBadgeId}
 * 로 중복 수여를 방지한다.</p>
 *
 * @since 2026-04-23
 */
@Component
public class BadgePolicy {

    /**
     * 사용자 진행 상태에 따라 수여 대상 뱃지 코드 목록을 반환한다.
     *
     * <p>이미 보유한 뱃지 여부는 호출자가 판단한다 (Idempotent 보장).</p>
     *
     * @param snapshot 사용자 진행 상태 스냅샷
     * @return 수여 기준을 충족한 뱃지 코드 목록
     * @since 2026-04-23
     */
    public List<String> evaluateBadgesToAward(final BadgeProgressSnapshot snapshot) {
        final List<String> codes = new ArrayList<>();
        if (snapshot.participationAppliedCount() >= 1) {
            codes.add("FIRST_PARTICIPATION");
        }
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
