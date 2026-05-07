package kr.echoturtle.monolithicapp.notification.infrastructure.webpush;

import kr.echoturtle.monolithicapp.notification.domain.PushSubscription;
import kr.echoturtle.monolithicapp.notification.event.NotificationCreatedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Web Push 발송 sender — 외부 HTTP 호출만 담당한다.
 *
 * <p>트랜잭션을 절대 사용하지 않는다. 외부 HTTP 호출 중 DB connection 을 점유하지 않도록
 * 모든 DB 상태 갱신은 {@link WebPushFailureTracker} 의 REQUIRES_NEW 트랜잭션으로 위임한다.</p>
 *
 * <p>응답 코드별 처리 정책:
 * <ul>
 *   <li>201 / 202 — success, failure_count reset</li>
 *   <li>404 / 410 — permanent gone, 즉시 soft delete</li>
 *   <li>429 / 5xx — transient failure, failure_count++, 임계치 도달 시 disable</li>
 *   <li>400 / 403 / 413 — 서버 버그 또는 설정 오류, 로그 + metric (재시도 없음)</li>
 * </ul>
 * </p>
 *
 * @since 2026-05-07
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "notification.web-push", name = "enabled", havingValue = "true")
public class WebPushSender {

    private final WebPushClient client;
    private final WebPushPayloadBuilder payloadBuilder;
    private final WebPushFailureTracker failureTracker;
    private final WebPushMetrics metrics;
    private final WebPushProperties properties;

    /**
     * 단일 구독에 Web Push payload 를 발송한다.
     *
     * <p>payload 가 RFC 8291 한계 (3993 octets) 를 초과하면 발송하지 않고 metric 만 기록한다.</p>
     *
     * @param event        발송 트리거가 된 알림 생성 이벤트
     * @param subscription 발송 대상 구독
     */
    public void send(final NotificationCreatedEvent event, final PushSubscription subscription) {
        final byte[] payload = this.payloadBuilder.build(event);
        if (this.payloadBuilder.isOverLimit(payload)) {
            log.warn("web push payload exceeded limit: notificationId={} size={}",
                    event.notificationId(), payload.length);
            this.metrics.recordSend("payload_too_large", Duration.ZERO);
            return;
        }

        final int ttlSeconds = resolveTtlSeconds();
        final WebPushSendResult result = this.client.send(subscription, payload, ttlSeconds);

        handleResult(result, subscription.getId(), event.notificationId().toString());
    }

    private void handleResult(
            final WebPushSendResult result,
            final java.util.UUID subscriptionId,
            final String notificationId) {
        final int status = result.statusCode();

        if (result.isSuccess()) {
            this.metrics.recordSend("success", result.latency());
            this.failureTracker.recordSuccess(subscriptionId);
            return;
        }

        if (status == 404 || status == 410) {
            log.info("web push permanent gone: subscriptionId={} status={}", subscriptionId, status);
            this.metrics.recordSend(String.valueOf(status), result.latency());
            this.failureTracker.recordPermanentGone(subscriptionId);
            return;
        }

        if (status == 429 || (status >= 500 && status <= 599)) {
            log.warn("web push transient failure: subscriptionId={} status={} reason={}",
                    subscriptionId, status, result.reasonPhrase());
            this.metrics.recordSend(status == 429 ? "429" : "5xx", result.latency());
            this.failureTracker.recordTransientFailure(subscriptionId);
            return;
        }

        // 400 / 403 / 413 및 기타 4xx — 서버 버그 또는 설정 오류
        log.warn("web push non-retryable error: subscriptionId={} notificationId={} status={} reason={}",
                subscriptionId, notificationId, status, result.reasonPhrase());
        this.metrics.recordSend("4xx", result.latency());
    }

    private int resolveTtlSeconds() {
        if (this.properties.sender() != null) {
            return this.properties.sender().ttlSeconds();
        }
        return 86400;
    }
}
