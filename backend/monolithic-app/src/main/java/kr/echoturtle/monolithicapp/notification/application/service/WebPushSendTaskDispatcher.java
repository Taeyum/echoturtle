package kr.echoturtle.monolithicapp.notification.application.service;

import kr.echoturtle.monolithicapp.notification.domain.PushSubscription;
import kr.echoturtle.monolithicapp.notification.event.NotificationCreatedEvent;
import kr.echoturtle.monolithicapp.notification.infrastructure.webpush.WebPushSender;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 단일 구독에 대한 Web Push 발송 작업을 위임하는 dispatcher.
 *
 * <p>트랜잭션을 열지 않는다. 실제 HTTP 발송은 {@link WebPushSender} 에 위임하며,
 * 예외 발생 시 로그를 남기고 다른 구독 발송에 영향을 주지 않는다.</p>
 *
 * @since 2026-05-07
 */
@Slf4j
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "notification.web-push", name = "enabled", havingValue = "true")
public class WebPushSendTaskDispatcher {

    private final WebPushSender webPushSender;

    /**
     * 단일 구독에 Web Push 를 발송한다.
     *
     * <p>발송 중 예외가 발생해도 다른 구독 발송이 중단되지 않도록 예외를 내부에서 처리한다.</p>
     *
     * @param event        발송 트리거가 된 알림 생성 이벤트
     * @param subscription 발송 대상 구독
     */
    public void dispatch(final NotificationCreatedEvent event, final PushSubscription subscription) {
        try {
            this.webPushSender.send(event, subscription);
        } catch (final Exception ex) {
            log.warn("web push dispatch failed subscriptionId={} notificationId={}",
                    subscription.getId(), event.notificationId(), ex);
        }
    }
}
