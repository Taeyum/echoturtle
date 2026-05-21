package kr.echoturtle.monolithicapp.engagement.application.listener;

import kr.echoturtle.monolithicapp.engagement.event.PointsEarnedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 포인트 적립 알림을 발송하는 리스너.
 *
 * <p>AFTER_COMMIT phase + {@code @Async}로 동작하여 포인트 적립 트랜잭션 롤백 시 알림을 발송하지 않는다.</p>
 * <p>알림 발송은 {@link PointsEarnedNotificationSender}에 위임하여
 * {@code REQUIRES_NEW(timeout=5)} 트랜잭션 격리를 보장한다 (ADR-986 패턴).</p>
 *
 * @since 2026-05-08
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PointsEarnedNotifier {

    private final PointsEarnedNotificationSender pointsEarnedNotificationSender;

    /**
     * 포인트 적립 이벤트를 수신하여 사용자에게 포인트 적립 알림을 발송한다.
     *
     * @param event 포인트 적립 이벤트
     * @since 2026-05-08
     */
    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onPointsEarned(final PointsEarnedEvent event) {
        try {
            this.pointsEarnedNotificationSender.send(
                    event.raidId(),
                    event.userId(),
                    event.earnedPoints(),
                    event.source()
            );
            log.info("points earned notification sent: userId={}, raidId={}, points={}, source={}",
                    event.userId(), event.raidId(), event.earnedPoints(), event.source());
        } catch (RuntimeException e) {
            log.warn("points earned notification failed: userId={}, raidId={}, source={}",
                    event.userId(), event.raidId(), event.source(), e);
        }
    }
}
