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

    /**
     * 알림 생성 이벤트를 수신하여 해당 사용자의 WebSocket 채널로 실시간 메시지를 전송한다.
     *
     * <p>트랜잭션 커밋 이후 {@code notificationCreationExecutor} 스레드 풀에서 비동기로 실행된다.
     * 전송 실패 시 예외를 던지지 않고 경고 로그만 남긴다.</p>
     *
     * @param event 알림 생성 이벤트
     * @since 2026-04-28
     */
    @Async("notificationCreationExecutor")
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
