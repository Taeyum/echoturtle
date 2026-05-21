package kr.echoturtle.monolithicapp.notification.infrastructure.webpush;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Set;

/**
 * Web Push 발송 metric 책임 컴포넌트.
 *
 * <p>label cardinality 제한을 강제하기 위해 모든 metric 발행은 본 클래스를 통해 수행한다.
 * userId / subscriptionId / endpoint / endpoint host 같은 high-cardinality 값은 절대 label 로 사용하지 않는다.</p>
 *
 * <p>허용 result 값: {@code success}, {@code 404}, {@code 410}, {@code 429},
 * {@code 4xx}, {@code 5xx}, {@code payload_too_large}, {@code other}</p>
 *
 * @since 2026-05-07
 */
@Component
@RequiredArgsConstructor
public class WebPushMetrics {

    private static final Set<String> ALLOWED_RESULTS = Set.of(
            "success", "404", "410", "429", "4xx", "5xx", "payload_too_large", "other"
    );

    private final MeterRegistry registry;

    /**
     * Web Push 발송 결과를 counter 와 latency timer 에 기록한다.
     *
     * <p>허용 whitelist 에 없는 result 값은 {@code other} 로 normalize 한다.</p>
     *
     * @param rawResult 발송 결과 분류 문자열
     * @param latency   발송 소요 시간
     */
    public void recordSend(final String rawResult, final Duration latency) {
        final String result = normalize(rawResult);
        Counter.builder("web_push_sent_total")
                .tag("result", result)
                .register(this.registry)
                .increment();
        Timer.builder("web_push_send_latency_seconds")
                .tag("result", result)
                .register(this.registry)
                .record(latency);
    }

    /**
     * cleanup batch 가 비활성 처리한 만료 구독 수를 기록한다.
     *
     * @param count 비활성 처리된 row 수
     */
    public void recordCleanup(final int count) {
        Counter.builder("push_subscription_expired_cleaned_total")
                .register(this.registry)
                .increment(count);
    }

    private static String normalize(final String result) {
        return ALLOWED_RESULTS.contains(result) ? result : "other";
    }
}
