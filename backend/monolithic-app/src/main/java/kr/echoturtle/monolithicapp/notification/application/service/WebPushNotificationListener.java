package kr.echoturtle.monolithicapp.notification.application.service;

import kr.echoturtle.monolithicapp.notification.event.NotificationCreatedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 알림 생성 트랜잭션 commit 완료 후 Web Push 발송을 비동기로 트리거한다.
 *
 * <p>{@link TransactionPhase#AFTER_COMMIT} 으로 비즈니스 트랜잭션 commit 이후에만 발송되므로
 * in-app 알림 저장에 실패하면 Web Push 도 발송되지 않는다.
 * {@code notificationWebPushExecutor} thread pool 에서 비동기로 실행되어 caller 트랜잭션에 영향을 주지 않는다.</p>
 *
 * @since 2026-05-07
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "notification.web-push", name = "enabled", havingValue = "true")
public class WebPushNotificationListener {

    private final WebPushFanoutService webPushFanoutService;

    /**
     * 알림 생성 이벤트를 수신하여 Web Push fanout 을 수행한다.
     *
     * <p>fanout 중 발생하는 예외는 로그로 기록하고 이벤트 발행자에게 전파하지 않는다.</p>
     *
     * @param event 알림 생성 이벤트
     */
    @Async("notificationWebPushExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void on(final NotificationCreatedEvent event) {
        try {
            this.webPushFanoutService.fanOut(event);
        } catch (final Exception ex) {
            log.warn("web push fan-out failed: notificationId={} type={}",
                    event.notificationId(), event.type(), ex);
        }
    }
}
