package kr.echoturtle.monolithicapp.engagement.application.listener;

import kr.echoturtle.monolithicapp.engagement.event.RaidCompletedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class RaidCompletedNotifier {

    private final RaidEndNotificationSender raidEndNotificationSender;

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onRaidCompleted(final RaidCompletedEvent event) {
        int sent = 0;
        for (final UUID participantUserId : event.verifiedParticipantUserIds()) {
            try {
                this.raidEndNotificationSender.send(event.raidId(), participantUserId);
                sent++;
            } catch (RuntimeException e) {
                log.warn("raid end notification skipped: raidId={}, userId={}",
                        event.raidId(), participantUserId, e);
            }
        }
        log.info("raid end notifications processed: raidId={}, requested={}, sent={}",
                event.raidId(), event.verifiedParticipantUserIds().size(), sent);
    }
}
