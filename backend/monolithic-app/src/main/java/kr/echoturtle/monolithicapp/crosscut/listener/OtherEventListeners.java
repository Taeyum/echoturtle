package kr.echoturtle.monolithicapp.crosscut.listener;

import kr.echoturtle.monolithicapp.auth.event.UserPromotedEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 복수 도메인에 걸친 부수 효과 이벤트 리스너 모음.
 *
 * <p>향후 알림·분석 등 독립 기능으로 확장하기 위한 cross-cutting 진입점이다.
 * 현재는 로그 기록만 수행하는 placeholder이며, 실제 구독자 구현은 후속 이슈에서 추가한다.</p>
 *
 * @since 2026-04-24
 */
@Component
@Slf4j
class OtherEventListeners {

    /**
     * 게스트 → 등록 회원 전환 이벤트를 수신하여 로그에 기록한다.
     *
     * <p>향후 알림 서비스·마케팅 트리거 연동 예정.</p>
     *
     * @param event 사용자 프로모션 이벤트
     * @since 2026-04-24
     */
    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onUserPromoted(final UserPromotedEvent event) {
        log.info("사용자 프로모션 — userId={}, from={} to={}",
                event.userId(), event.previousAccountState(), event.newAccountState());
    }
}
