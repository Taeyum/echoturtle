package kr.echoturtle.monolithicapp.notification.infrastructure.webpush;

import kr.echoturtle.monolithicapp.notification.domain.PushSubscription;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import nl.martijndwars.webpush.Notification;
import nl.martijndwars.webpush.PushService;
import nl.martijndwars.webpush.Subscription;
import org.apache.http.HttpResponse;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.DependsOn;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;

/**
 * webpush-java 5.x 의 {@link PushService} 를 호출하는 infrastructure adapter.
 *
 * <p>라이브러리의 Notification / Subscription 변환, response status 추출을
 * 모두 본 adapter 안에서 처리한다. 라이브러리 버전이 바뀌어도 다른 layer 는 영향 없다.</p>
 *
 * <p>{@code notification.web-push.enabled=true} 일 때만 Bean 이 생성된다.</p>
 *
 * @since 2026-05-07
 */
@Slf4j
@Component
@RequiredArgsConstructor
@DependsOn("bouncyCastleProviderInitializer")
@ConditionalOnProperty(prefix = "notification.web-push", name = "enabled", havingValue = "true")
public class WebPushJavaClient implements WebPushClient {

    private final PushService pushService;

    /**
     * 단일 subscription 에 payload 를 VAPID 서명하여 전송한다.
     *
     * <p>동기 블로킹 방식으로 HTTP 요청을 수행한다. 호출 스레드는 {@code notificationWebPushExecutor} 에서
     * 분리된 스레드이므로 caller 트랜잭션에 영향을 주지 않는다.</p>
     *
     * @param subscription 발송 대상 구독 (endpoint / p256dh / auth)
     * @param payload      RFC 8291 암호화 전 plaintext bytes (≤ 3993 octets)
     * @param ttlSeconds   RFC 8030 §5.2 TTL (초)
     * @return 발송 결과 (statusCode / reasonPhrase / latency)
     */
    @Override
    public WebPushSendResult send(
            final PushSubscription subscription,
            final byte[] payload,
            final int ttlSeconds) {
        final Instant start = Instant.now();
        try {
            final Notification notification = Notification.builder()
                    .endpoint(subscription.getEndpoint())
                    .userPublicKey(subscription.getP256dh())
                    .userAuth(subscription.getAuth())
                    .payload(payload)
                    .ttl(ttlSeconds)
                    .build();

            final HttpResponse response = this.pushService.send(notification);
            final int statusCode = response.getStatusLine().getStatusCode();
            final String reasonPhrase = response.getStatusLine().getReasonPhrase();
            final Duration latency = Duration.between(start, Instant.now());
            return new WebPushSendResult(statusCode, reasonPhrase, latency);
        } catch (final Exception ex) {
            log.warn("web push send failed subscriptionId={}", subscription.getId(), ex);
            final Duration latency = Duration.between(start, Instant.now());
            return new WebPushSendResult(500, ex.getMessage() != null ? ex.getMessage() : "internal error", latency);
        }
    }
}
