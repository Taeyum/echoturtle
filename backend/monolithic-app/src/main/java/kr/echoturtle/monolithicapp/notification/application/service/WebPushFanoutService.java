package kr.echoturtle.monolithicapp.notification.application.service;

import kr.echoturtle.monolithicapp.notification.application.port.NotificationPreferenceQueryPort;
import kr.echoturtle.monolithicapp.notification.domain.PushSubscription;
import kr.echoturtle.monolithicapp.notification.event.NotificationCreatedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * 알림 이벤트를 수신하여 활성 구독 전체에 Web Push 를 분배하는 fanout orchestrator.
 *
 * <p>트랜잭션을 열지 않는다 (외부 HTTP 호출 동안 DB connection 점유 방지).
 * DB 조회는 {@link NotificationPreferenceQueryPort} 와 {@link PushSubscriptionTargetQueryService}
 * (각자 {@code readOnly=true}) 에 위임하고, 실제 발송은 {@link WebPushSendTaskDispatcher} 가 담당한다.</p>
 *
 * @since 2026-05-07
 */
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "notification.web-push", name = "enabled", havingValue = "true")
public class WebPushFanoutService {

    private final NotificationPreferenceQueryPort prefQuery;
    private final PushSubscriptionTargetQueryService subQuery;
    private final WebPushSendTaskDispatcher dispatcher;
    private final Clock systemClock;

    /**
     * 알림 생성 이벤트를 수신하여 사용자의 모든 활성 구독으로 Web Push 를 발송한다.
     *
     * <p>webPushEnabled 가 off 이거나 활성 구독이 없으면 조용히 반환한다.</p>
     *
     * @param event 알림 생성 이벤트 (userId / type / title / body / notificationId)
     */
    public void fanOut(final NotificationCreatedEvent event) {
        final OffsetDateTime now = OffsetDateTime.now(this.systemClock);
        final UUID userId = event.userId();

        if (!this.prefQuery.isWebPushAllowed(userId, event.type())) {
            return;
        }
        final List<PushSubscription> subs = this.subQuery.findActiveByUserId(userId, now);
        if (subs.isEmpty()) {
            return;
        }
        subs.forEach(sub -> this.dispatcher.dispatch(event, sub));
    }
}
