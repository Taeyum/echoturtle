package kr.echoturtle.monolithicapp.engagement.event.listener;

import kr.echoturtle.monolithicapp.engagement.event.ParticipationVerifiedEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 거북이 통계 관련 도메인 이벤트 리스너.
 *
 * <p>{@link ParticipationVerifiedEvent} 수신은 {@link kr.echoturtle.monolithicapp.engagement.application.TurtleStatsWriter#settleOne}
 * 멱등성 미보장으로 SKIP한다. {@code Participation.markCompleted}는 status가 {@code VERIFIED}가 아닌 경우
 * {@link IllegalStateException}을 던지므로, 동일 participation에 대해 이중 호출 시 예외가 발생한다.
 * 레이드 종료 시 {@link kr.echoturtle.monolithicapp.engagement.application.RewardSettlementService#onRaidCompleted}가
 * 동일 participation에 대해 다시 {@code settleOne}을 호출하는 구조이므로, {@code ParticipationVerifiedEvent}
 * 핸들러에서 정산을 수행하면 중복 정산이 발생한다.</p>
 *
 * <p>향후 {@code Participation.isSettled()} 가드 메서드 또는 별도 정산 완료 상태 플래그를 도입하면
 * 이 리스너에서 즉시 정산(실시간 피드백 단축)이 가능하다.</p>
 *
 * @since 2026-04-24
 */
@Component
@Slf4j
class TurtleStatsListener {

    /**
     * QR 인증 완료 이벤트를 수신한다.
     *
     * <p>{@link kr.echoturtle.monolithicapp.engagement.application.TurtleStatsWriter#settleOne}의
     * 멱등성이 보장되지 않아 현재 구현이 비활성화되어 있다. 중복 정산 방지 메커니즘 도입 후 활성화한다.</p>
     *
     * @param event QR 인증 완료 이벤트
     * @since 2026-04-24
     */
    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void on(final ParticipationVerifiedEvent event) {
        log.warn("TurtleStatsListener.on(ParticipationVerifiedEvent) — 멱등성 미보장으로 정산 SKIP. "
                + "participationId={}, userId={}. "
                + "레이드 종료 시 RewardSettlementService가 일괄 정산한다.",
                event.participationId(), event.userId());
    }
}
