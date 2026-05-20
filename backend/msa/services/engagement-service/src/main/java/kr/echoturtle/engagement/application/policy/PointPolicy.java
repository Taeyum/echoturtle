package kr.echoturtle.engagement.application.policy;

import org.springframework.stereotype.Component;

/**
 * 포인트 적립 정책 — BR-RAID-007 핵심 구현체.
 *
 * <p>정책 버전은 {@link #VERSION} 상수로 관리한다. 정책 변경 시 VERSION 을
 * bump 하고 신규 메서드를 추가한다.</p>
 *
 * <p>BR-RAID-007 — {@code actorStateAtCreation=GUEST} 인 참여자는 상태와 무관하게
 * 0 점을 수령한다. 호출자는 GUEST 인 경우 적재 자체를 skip 한다.</p>
 *
 * @since 2026-05-20
 */
@Component
public class PointPolicy {

    /**
     * 현행 정책 버전 식별자.
     */
    public static final String VERSION = "v1";

    /**
     * 레이드 참여 신청 보상 포인트를 반환한다.
     *
     * @return 참여 신청 보상 포인트 (5)
     * @since 2026-05-20
     */
    public int participationApplyReward() {
        return 5;
    }

    /**
     * QR 인증 완료 보상 포인트를 반환한다.
     *
     * @return QR 인증 보상 포인트 (20)
     * @since 2026-05-20
     */
    public int participationVerifyReward() {
        return 20;
    }

    /**
     * 시민 클린업 주최자 보너스를 계산한다.
     *
     * <p>레이드 종료 시점 VERIFIED 인원이 10 명 미만이면 0 점을 반환하여
     * 보상 자체를 skip 시킨다. 10 명 이상이면 고정 보너스 20 점에
     * VERIFIED 인원 수를 가산한 값을 지급한다.</p>
     *
     * @param verifiedCount 종료 시점 VERIFIED 참여자 수 (0 이상)
     * @return 주최자 보너스 포인트 (음수 아님)
     * @since 2026-05-20
     */
    public int calculateCitizenHostBonus(final int verifiedCount) {
        if (verifiedCount < 10) {
            return 0;
        }
        return 20 + verifiedCount;
    }
}
