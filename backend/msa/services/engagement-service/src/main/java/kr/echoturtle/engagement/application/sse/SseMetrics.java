package kr.echoturtle.engagement.application.sse;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

/**
 * SSE stream 운영 지표를 Micrometer에 등록하고 증가시킨다.
 *
 * <p>Prometheus scrape를 통해 활성 연결 수, ticket 발급/소비, 이벤트 전송 수를
 * 모니터링할 수 있다.</p>
 *
 * @since 2026-05
 */
@Component
public class SseMetrics {

    private final Counter ticketsIssued;
    private final Counter ticketsConsumed;
    private final Counter eventsSent;
    private final Counter connectionsClosed;

    /**
     * SSE metric counter와 gauge를 등록한다.
     *
     * @param meterRegistry   Micrometer registry
     * @param emitterRegistry 열린 SSE 연결 수를 제공하는 registry
     * @since 2026-05
     */
    public SseMetrics(final MeterRegistry meterRegistry, final EmitterRegistry emitterRegistry) {
        meterRegistry.gauge("engagement.sse.open_connections", emitterRegistry,
                EmitterRegistry::openConnectionCount);
        this.ticketsIssued = Counter.builder("engagement.sse.tickets.issued")
                .description("SSE ticket 발급 횟수")
                .register(meterRegistry);
        this.ticketsConsumed = Counter.builder("engagement.sse.tickets.consumed")
                .description("SSE ticket 소비 횟수")
                .register(meterRegistry);
        this.eventsSent = Counter.builder("engagement.sse.events.sent")
                .description("trash-detected SSE 이벤트 전송 횟수")
                .register(meterRegistry);
        this.connectionsClosed = Counter.builder("engagement.sse.connections.closed")
                .description("SSE 연결 종료 횟수")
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
     * Redis에서 payload를 가진 ticket이 소비된 횟수를 증가시킨다.
     *
     * @since 2026-05
     */
    public void incrementTicketsConsumed() {
        this.ticketsConsumed.increment();
    }

    /**
     * trash-detected SSE 이벤트 전송 횟수를 증가시킨다.
     *
     * @since 2026-05
     */
    public void incrementEventsSent() {
        this.eventsSent.increment();
    }

    /**
     * SSE 연결 종료 횟수를 증가시킨다.
     *
     * @since 2026-05
     */
    public void incrementConnectionsClosed() {
        this.connectionsClosed.increment();
    }
}
