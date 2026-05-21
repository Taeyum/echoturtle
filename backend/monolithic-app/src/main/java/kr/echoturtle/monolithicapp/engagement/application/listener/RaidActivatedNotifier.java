package kr.echoturtle.monolithicapp.engagement.application.listener;

import kr.echoturtle.monolithicapp.engagement.event.RaidActivatedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.UUID;

/**
 * 레이드 활성화 알림을 발송하는 리스너.
 *
 * <p>AFTER_COMMIT phase + {@code @Async} 로 동작하여 활성화 트랜잭션 롤백 시 알림을 발송하지 않는다.</p>
 * <p>사용자별 알림 발송은 {@link RaidStartNotificationSender}에 위임하여
 * 한 명 실패가 다른 사용자에게 영향을 주지 않도록 격리한다 (ADR-986 패턴).</p>
 *
 * @since 2026-05-08
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RaidActivatedNotifier {

    private final RaidStartNotificationSender raidStartNotificationSender;

    /**
     * 레이드 활성화 이벤트를 수신하여 참여자에게 시작 알림을 발송한다.
     *
     * @param event 레이드 활성화 이벤트
     * @since 2026-05-08
     */
    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onRaidActivated(final RaidActivatedEvent event) {
        int sent = 0;
        for (final UUID userId : event.registeredParticipantUserIds()) {
            try {
                this.raidStartNotificationSender.send(event.raidId(), userId);
                sent++;
            } catch (RuntimeException e) {
                log.warn("raid start notification skipped: raidId={}, userId={}",
                        event.raidId(), userId, e);
            }
        }
        log.info("raid start notifications processed: raidId={}, requested={}, sent={}",
                event.raidId(), event.registeredParticipantUserIds().size(), sent);
    }
}
