package kr.echoturtle.engagement.application.policy;

/**
 * 뱃지 지급 판정에 필요한 사용자 진행 상태 스냅샷.
 *
 * <p>불변 record 로 설계하여 {@link BadgePolicy#evaluateBadgesToAward} 호출 시
 * 스냅샷 조작 없이 평가 결과를 보장한다.</p>
 *
 * @param totalPoints                현재 누적 포인트
 * @param participationAppliedCount  레이드 참여 신청 횟수
 * @param participationVerifiedCount QR 인증 완료 횟수
 * @param maxVerifiedStreakDays      QR 인증 완료 기준 최대 연속 활동 일수 (KST 기준)
 * @param hostBonusAwardedCount      시민 클린업 주최 보너스 횟수
 * @since 2026-05-20
 */
public record BadgeProgressSnapshot(
        int totalPoints,
        long participationAppliedCount,
        long participationVerifiedCount,
        int maxVerifiedStreakDays,
        long hostBonusAwardedCount
) {
}
