package kr.echoturtle.monolithicapp.engagement.application.policy;

import kr.echoturtle.monolithicapp.engagement.domain.ActorState;
import kr.echoturtle.monolithicapp.engagement.domain.ParticipationStatus;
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
     * 레이드 완료 보상 포인트를 계산한다.
     *
     * <p>BR-RAID-007 규칙:</p>
     * <ul>
     *   <li>{@code actorStateAtCreation = REGISTERED} + {@code status = COMPLETED} → 50점</li>
     *   <li>그 외 조합 (GUEST, 미완료 등) → 0점</li>
     * </ul>
     *
     * @param actorStateAtCreation 참여 시점의 계정 상태 (영구 보존 값)
     * @param status               현재 참여 상태
     * @return 지급할 포인트 (0 이상)
     * @since 2026-04-23
     */
    public int calculateRaidCompletionReward(final ActorState actorStateAtCreation, final ParticipationStatus status) {
        if (actorStateAtCreation != ActorState.REGISTERED) {
            return 0;
        }
        if (status != ParticipationStatus.COMPLETED) {
            return 0;
        }
        return 50;
    }

    /**
     * QR 인증 완료 보상 포인트를 반환한다.
     *
     * @return QR 인증 보상 포인트 (30)
     * @since 2026-04-23
     */
    public int qrVerifyReward() {
        return 30;
    }

    /**
     * 사진 업로드 보상 포인트를 반환한다.
     *
     * @return 사진 업로드 보상 포인트 (30)
     * @since 2026-04-23
     */
    public int photoUploadReward() {
        return 30;
    }
}
