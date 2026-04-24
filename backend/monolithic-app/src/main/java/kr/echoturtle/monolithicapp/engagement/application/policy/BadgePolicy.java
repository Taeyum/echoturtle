package kr.echoturtle.monolithicapp.engagement.application.policy;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 뱃지 수여 정책 — 누적 포인트 임계값 기반 뱃지 코드 목록을 반환한다.
 *
 * <p>임계값별 뱃지 코드:</p>
 * <ul>
 *   <li>100점 이상 → BRONZE</li>
 *   <li>500점 이상 → SILVER</li>
 *   <li>1000점 이상 → GOLD</li>
 *   <li>5000점 이상 → PLATINUM</li>
 * </ul>
 *
 * <p>반환된 코드는 {@code engagement_badge.code}와 매핑된다.
 * Idempotent 설계: 호출자({@link kr.echoturtle.monolithicapp.engagement.application.TurtleStatsWriter})가
 * {@link kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.UserBadgeRepository#existsByUserIdAndBadgeId}
 * 로 중복 수여를 방지한다.</p>
 *
 * @since 2026-04-23
 */
@Component
public class BadgePolicy {

    /**
     * 누적 포인트에 따라 수여 대상 뱃지 코드 목록을 반환한다.
     *
     * <p>이미 보유한 뱃지 여부는 호출자가 판단한다 (Idempotent 보장).</p>
     *
     * @param totalPoints 사용자의 현재 누적 포인트
     * @return 수여 기준을 충족한 뱃지 코드 목록 (포인트 오름차순)
     * @since 2026-04-23
     */
    public List<String> evaluateBadgesToAward(final int totalPoints) {
        List<String> codes = new ArrayList<>();
        if (totalPoints >= 100) {
            codes.add("BRONZE");
        }
        if (totalPoints >= 500) {
            codes.add("SILVER");
        }
        if (totalPoints >= 1000) {
            codes.add("GOLD");
        }
        if (totalPoints >= 5000) {
            codes.add("PLATINUM");
        }
        return codes;
    }
}
