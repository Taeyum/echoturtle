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
 * <p>현재 경험치 정책은 QR 인증 직후 서비스 계층에서 직접 처리된다.
 * 이 리스너는 과거 정산 흐름 제거 이후 no-op 상태로 유지된다.</p>
 *
 * @since 2026-04-24
 */
@Component
@Slf4j
class TurtleStatsListener {

    /**
     * QR 인증 완료 이벤트를 수신한다.
     *
     * <p>레거시 정산 흐름 제거 이후 별도 후처리 없이 로그만 남긴다.</p>
     *
     * @param event QR 인증 완료 이벤트
     * @since 2026-04-24
     */
    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void on(final ParticipationVerifiedEvent event) {
        log.debug("TurtleStatsListener.on(ParticipationVerifiedEvent) — legacy listener no-op. "
                + "participationId={}, userId={}.",
                event.participationId(), event.userId());
    }
}
