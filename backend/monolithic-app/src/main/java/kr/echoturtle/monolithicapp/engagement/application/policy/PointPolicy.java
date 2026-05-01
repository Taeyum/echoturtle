package kr.echoturtle.monolithicapp.engagement.application.policy;

import org.springframework.stereotype.Component;

/**
 * 포인트 적립 정책 — BR-RAID-007 핵심 구현체.
 *
 * <p>정책 버전은 {@link #VERSION} 상수로 관리하며, {@link kr.echoturtle.monolithicapp.engagement.domain.ActivityLog}의
 * {@code point_policy_version} 컬럼에 기록된다. 정책 변경 시 VERSION을 bump하고 신규 메서드를 추가한다.</p>
 *
 * <p>BR-RAID-007: {@code actorStateAtCreation=GUEST}인 참여자는 상태와 무관하게 0점을 수령한다.</p>
 *
 * @since 2026-04-23
 */
@Component
public class PointPolicy {

    /**
     * 현행 정책 버전 식별자 — {@code ActivityLog.point_policy_version} 컬럼에 기록된다.
     */
    public static final String VERSION = "v1";

    /**
     * 레이드 참여 신청 보상 포인트를 반환한다.
     *
     * @return 참여 신청 보상 포인트 (5)
     * @since 2026-05-01
     */
    public int participationApplyReward() {
        return 5;
    }

    /**
     * QR 인증 완료 보상 포인트를 반환한다.
     *
     * @return QR 인증 보상 포인트 (20)
     * @since 2026-05-01
     */
    public int participationVerifyReward() {
        return 20;
    }

    /**
     * 시민 클린업 주최자 보너스를 계산한다.
     *
     * <p>종료 시점 VERIFIED 인원이 10명 미만이면 보상하지 않는다.
     * 10명 이상이면 {@code 20 + verifiedCount} 를 지급한다.</p>
     *
     * @param verifiedCount 종료 시점 VERIFIED 인원 수
     * @return 주최자 보너스 포인트
     * @since 2026-05-01
     */
    public int calculateCitizenHostBonus(final int verifiedCount) {
        if (verifiedCount < 10) {
            return 0;
        }
        return 20 + verifiedCount;
    }

    /**
     * QR 인증 완료 보상 포인트를 반환한다.
     *
     * @return QR 인증 보상 포인트 (20)
     * @since 2026-04-23
     */
    public int qrVerifyReward() {
        return 20;
    }

    /**
     * 사진 업로드 보상 포인트를 반환한다.
     *
     * @return 사진 업로드 보상 포인트 (0)
     * @since 2026-04-23
     */
    public int photoUploadReward() {
        return 0;
    }
}
