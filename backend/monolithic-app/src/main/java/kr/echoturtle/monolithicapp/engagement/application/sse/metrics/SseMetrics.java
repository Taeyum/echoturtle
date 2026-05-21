package kr.echoturtle.monolithicapp.engagement.application.sse.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import kr.echoturtle.monolithicapp.engagement.application.sse.EmitterRegistry;
import org.springframework.stereotype.Component;

/**
 * SSE stream 운영 지표를 Micrometer 에 등록하고 증가시킨다.
 *
 * @since 2026-05
 */
@Component
public class SseMetrics {

    private final Counter ticketsIssued;
    private final Counter ticketsConsumed;
    private final Counter replayCallsWithItems;
    private final Counter replayCallsEmpty;

    /**
     * SSE metric counter 와 gauge 를 등록한다.
     *
     * @param meterRegistry Micrometer registry
     * @param emitterRegistry 열린 SSE 연결 수를 제공하는 registry
     * @since 2026-05
     */
    public SseMetrics(final MeterRegistry meterRegistry, final EmitterRegistry emitterRegistry) {
        meterRegistry.gauge("engagement.sse.openEmitters", emitterRegistry, EmitterRegistry::openConnectionCount);
        this.ticketsIssued = Counter.builder("engagement.sse.tickets.issued")
                .register(meterRegistry);
        this.ticketsConsumed = Counter.builder("engagement.sse.tickets.consumed")
                .register(meterRegistry);
        this.replayCallsWithItems = Counter.builder("engagement.sse.replay.calls")
                .tag("hasItems", "true")
                .register(meterRegistry);
        this.replayCallsEmpty = Counter.builder("engagement.sse.replay.calls")
                .tag("hasItems", "false")
                .register(meterRegistry);
    }

    /**
     * SSE ticket 발급 성공 횟수를 증가시킨다.
     *
     * @since 2026-05
     */
    public void incrementTicketsIssued() {
        this.ticketsIssued.increment();
    }

    /**
     * Redis 에서 payload 를 가진 ticket 이 소비된 횟수를 증가시킨다.
     *
     * @since 2026-05
     */
    public void incrementTicketsConsumed() {
        this.ticketsConsumed.increment();
    }

    /**
     * Last-Event-ID replay 호출 횟수를 결과 존재 여부 tag 로 증가시킨다.
     *
     * @param hasItems replay 결과가 하나 이상이면 true
     * @since 2026-05
     */
    public void incrementReplayCalls(final boolean hasItems) {
        if (hasItems) {
            this.replayCallsWithItems.increment();
            return;
        }
        this.replayCallsEmpty.increment();
    }
}
