package kr.echoturtle.monolithicapp.engagement.application.sse.metrics;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import kr.echoturtle.monolithicapp.engagement.application.sse.EmitterRegistry;
import kr.echoturtle.monolithicapp.engagement.application.sse.SseConnection;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link SseMetrics} 단위 테스트.
 *
 * @since 2026-05
 */
@DisplayName("SseMetrics 단위 테스트")
class SseMetricsTest {

    @Test
    @DisplayName("ticket issued/consumed counter 를 증가시킨다")
    void ticketCounters_increment() {
        final SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
        final SseMetrics metrics = new SseMetrics(meterRegistry, new EmitterRegistry());

        metrics.incrementTicketsIssued();
        metrics.incrementTicketsIssued();
        metrics.incrementTicketsConsumed();

        assertThat(meterRegistry.counter("engagement.sse.tickets.issued").count()).isEqualTo(2.0);
        assertThat(meterRegistry.counter("engagement.sse.tickets.consumed").count()).isEqualTo(1.0);
    }

    @Test
    @DisplayName("replay call counter 는 hasItems tag 별로 증가한다")
    void replayCounters_incrementByHasItemsTag() {
        final SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
        final SseMetrics metrics = new SseMetrics(meterRegistry, new EmitterRegistry());

        metrics.incrementReplayCalls(true);
        metrics.incrementReplayCalls(false);
        metrics.incrementReplayCalls(false);

        assertThat(meterRegistry.counter("engagement.sse.replay.calls", "hasItems", "true").count())
                .isEqualTo(1.0);
        assertThat(meterRegistry.counter("engagement.sse.replay.calls", "hasItems", "false").count())
                .isEqualTo(2.0);
    }

    @Test
    @DisplayName("openEmitters gauge 는 EmitterRegistry 의 현재 연결 수를 반영한다")
    void openEmittersGauge_reflectsRegistryCount() {
        final SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
        final EmitterRegistry emitterRegistry = new EmitterRegistry();
        new SseMetrics(meterRegistry, emitterRegistry);
        final UUID raidId = UUID.randomUUID();
        final UUID connectionId = UUID.randomUUID();
        emitterRegistry.register(raidId, new SseConnection(
                connectionId,
                UUID.randomUUID(),
                new SseEmitter(Long.MAX_VALUE)
        ));

        assertThat(meterRegistry.find("engagement.sse.openEmitters").gauge().value()).isEqualTo(1.0);

        emitterRegistry.deregister(raidId, connectionId);

        assertThat(meterRegistry.find("engagement.sse.openEmitters").gauge().value()).isZero();
    }
}
