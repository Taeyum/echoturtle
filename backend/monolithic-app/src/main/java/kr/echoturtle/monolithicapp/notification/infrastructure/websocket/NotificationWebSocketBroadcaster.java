package kr.echoturtle.monolithicapp.notification.infrastructure.websocket;

import kr.echoturtle.monolithicapp.notification.event.NotificationCreatedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationWebSocketBroadcaster {

    private static final String DESTINATION = "/queue/notifications";

    private final SimpMessagingTemplate messagingTemplate;

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onNotificationCreated(final NotificationCreatedEvent event) {
        final String userDestination = event.userId().toString();
        final NotificationRealtimeMessage payload = NotificationRealtimeMessage.created(event);
        try {
            this.messagingTemplate.convertAndSendToUser(userDestination, DESTINATION, payload);
            log.debug("notification websocket broadcast completed: userId={}, notificationId={}",
                    event.userId(), event.notificationId());
        } catch (final Exception e) {
            log.warn("notification websocket broadcast failed: userId={}, notificationId={}, error={}",
                    event.userId(), event.notificationId(), e.getMessage());
        }
    }
}
