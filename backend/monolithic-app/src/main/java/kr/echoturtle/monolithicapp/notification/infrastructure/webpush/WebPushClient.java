package kr.echoturtle.monolithicapp.notification.infrastructure.webpush;

import kr.echoturtle.monolithicapp.notification.domain.PushSubscription;

/**
 * Web Push 발송용 client 인터페이스.
 *
 * <p>외부 webpush-java 라이브러리 API 변화는 구현체 ({@link WebPushJavaClient}) 안에서만 흡수한다.
 * sender / failure tracker / metrics 는 본 인터페이스만 참조해야 한다.</p>
 *
 * @since 2026-05-07
 */
public interface WebPushClient {

    /**
     * 단일 subscription 으로 payload 를 전송한다.
     *
     * @param subscription 발송 대상 (endpoint / p256dh / auth 보유)
     * @param payload      RFC 8291 plaintext 직렬화 결과 (≤ 3993 octets)
     * @param ttlSeconds   RFC 8030 §5.2 TTL (초)
     * @return 발송 결과 (HTTP status code, reason phrase, latency)
     */
    WebPushSendResult send(PushSubscription subscription, byte[] payload, int ttlSeconds);
}
