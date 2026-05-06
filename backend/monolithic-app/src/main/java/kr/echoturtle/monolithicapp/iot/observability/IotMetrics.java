package kr.echoturtle.monolithicapp.iot.observability;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import kr.echoturtle.monolithicapp.iot.config.IotAsyncConfig;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;

import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicLong;

/**
 * IoT MQTT 파이프라인의 8종 Micrometer 메트릭을 노출한다.
 *
 * <p>Counter 계열 6종과 Gauge 계열(executor 풀 상태) 3종을 등록한다.
 * 외부 호출자({@code MqttIotInboundAdapter}, service 계층)가 직접 incrementer 메서드를 호출하여 카운터를 증가시킨다.</p>
 *
 * <p>Counter 는 호출 시점에 {@link MeterRegistry}에 lazy 등록되므로,
 * Prometheus scrape 이전에 라벨 조합이 존재해야 하는 경우 pre-registration 이 필요하다.</p>
 *
 * <p>메트릭 목록:</p>
 * <ul>
 *   <li>{@code iot_message_received_total{topic}}</li>
 *   <li>{@code iot_message_invalid_total{topic, reason}}</li>
 *   <li>{@code iot_message_dropped_total{topic, reason}}</li>
 *   <li>{@code iot_processing_failed_total{topic, stage}}</li>
 *   <li>{@code iot_event_dedup_total{topic}}</li>
 *   <li>{@code iot_event_stale_total{topic}}</li>
 *   <li>{@code mqtt_disconnects_total}</li>
 *   <li>{@code iot_executor_active}, {@code iot_executor_queue_size}, {@code iot_executor_rejected_total} (Gauge)</li>
 * </ul>
 *
 * @since 2026-05
 */
@Slf4j
@Component
public class IotMetrics {

    private final MeterRegistry registry;
    private final ThreadPoolTaskExecutor iotWorkerExecutor;

    /** executor reject 누적값 — Gauge 로 노출 */
    private final AtomicLong rejectedCount = new AtomicLong(0L);

    /** Gauge 메트릭 이름 */
    private static final String METRIC_EXECUTOR_ACTIVE      = "iot_executor_active";
    private static final String METRIC_EXECUTOR_QUEUE_SIZE  = "iot_executor_queue_size";
    private static final String METRIC_EXECUTOR_REJECTED    = "iot_executor_rejected_total";

    /**
     * {@link MeterRegistry}와 IoT 전용 executor 를 주입받아 Gauge 메트릭을 등록한다.
     *
     * <p>{@code iotWorkerExecutor} Bean 의 선언 타입은 {@link Executor}이므로
     * 런타임에 {@link ThreadPoolTaskExecutor}로 캐스팅하여 풀 상태를 읽는다.</p>
     *
     * @param registry          Micrometer MeterRegistry
     * @param iotWorkerExecutor IoT 전용 스레드 풀 ({@link IotAsyncConfig#iotWorkerExecutor()} 참조)
     * @throws IllegalArgumentException iotWorkerExecutor 가 ThreadPoolTaskExecutor 인스턴스가 아닌 경우
     * @since 2026-05
     */
    public IotMetrics(
            final MeterRegistry registry,
            @Qualifier("iotWorkerExecutor") final Executor iotWorkerExecutor) {
        this.registry = registry;
        if (!(iotWorkerExecutor instanceof ThreadPoolTaskExecutor taskExecutor)) {
            throw new IllegalArgumentException(
                    "iotWorkerExecutor Bean 이 ThreadPoolTaskExecutor 타입이어야 합니다: "
                    + iotWorkerExecutor.getClass().getName());
        }
        this.iotWorkerExecutor = taskExecutor;
        registerExecutorGauges();
    }

    // ──────────────────────────────────────────────────────
    // Counter 계열 incrementer
    // ──────────────────────────────────────────────────────

    /**
     * MQTT 수신 메시지 수를 1 증가시킨다.
     *
     * @param topic MQTT topic 문자열
     * @since 2026-05
     */
    public void incReceived(final String topic) {
        Counter.builder("iot_message_received_total")
                .tag("topic", topic)
                .register(this.registry)
                .increment();
    }

    /**
     * 유효하지 않은 MQTT 메시지 수를 1 증가시킨다.
     *
     * @param topic  MQTT topic 문자열
     * @param reason 무효 사유 (예: MALFORMED_JSON, MISSING_FIELD)
     * @since 2026-05
     */
    public void incInvalid(final String topic, final String reason) {
        Counter.builder("iot_message_invalid_total")
                .tag("topic", topic)
                .tag("reason", reason)
                .register(this.registry)
                .increment();
    }

    /**
     * 드롭된 MQTT 메시지 수를 1 증가시킨다.
     *
     * @param topic  MQTT topic 문자열
     * @param reason 드롭 사유
     * @since 2026-05
     */
    public void incDropped(final String topic, final String reason) {
        Counter.builder("iot_message_dropped_total")
                .tag("topic", topic)
                .tag("reason", reason)
                .register(this.registry)
                .increment();
    }

    /**
     * MQTT 메시지 처리 실패 수를 1 증가시킨다.
     *
     * @param topic MQTT topic 문자열
     * @param stage 실패 발생 단계 (예: transport, parse, persist)
     * @since 2026-05
     */
    public void incProcessingFailed(final String topic, final String stage) {
        Counter.builder("iot_processing_failed_total")
                .tag("topic", topic)
                .tag("stage", stage)
                .register(this.registry)
                .increment();
    }

    /**
     * 중복 감지로 폐기된 이벤트 수를 1 증가시킨다.
     *
     * @param topic MQTT topic 문자열
     * @since 2026-05
     */
    public void incDedup(final String topic) {
        Counter.builder("iot_event_dedup_total")
                .tag("topic", topic)
                .register(this.registry)
                .increment();
    }

    /**
     * 타임스탬프 초과로 폐기된 stale 이벤트 수를 1 증가시킨다.
     *
     * @param topic MQTT topic 문자열
     * @since 2026-05
     */
    public void incStale(final String topic) {
        Counter.builder("iot_event_stale_total")
                .tag("topic", topic)
                .register(this.registry)
                .increment();
    }

    /**
     * MQTT 브로커 연결 해제 발생 수를 1 증가시킨다.
     *
     * @since 2026-05
     */
    public void incMqttDisconnect() {
        Counter.builder("mqtt_disconnects_total")
                .register(this.registry)
                .increment();
    }

    /**
     * executor reject 카운터를 1 증가시킨다.
     *
     * <p>{@link java.util.concurrent.ThreadPoolExecutor.CallerRunsPolicy} 와 조합하여 사용 시에도
     * 실제 reject 감지 목적으로 명시적으로 호출한다.</p>
     *
     * @since 2026-05
     */
    public void incExecutorRejected() {
        this.rejectedCount.incrementAndGet();
    }

    // ──────────────────────────────────────────────────────
    // Gauge 등록
    // ──────────────────────────────────────────────────────

    /**
     * IoT worker executor 풀 상태 3종 Gauge 를 MeterRegistry 에 등록한다.
     *
     * @since 2026-05
     */
    private void registerExecutorGauges() {
        Gauge.builder(METRIC_EXECUTOR_ACTIVE, this.iotWorkerExecutor,
                        executor -> executor.getThreadPoolExecutor().getActiveCount())
                .description("iot-worker 스레드 풀 활성 스레드 수")
                .register(this.registry);

        Gauge.builder(METRIC_EXECUTOR_QUEUE_SIZE, this.iotWorkerExecutor,
                        executor -> executor.getThreadPoolExecutor().getQueue().size())
                .description("iot-worker 스레드 풀 대기 큐 크기")
                .register(this.registry);

        Gauge.builder(METRIC_EXECUTOR_REJECTED, this.rejectedCount,
                        AtomicLong::doubleValue)
                .description("iot-worker 스레드 풀 reject 누적 수")
                .register(this.registry);
    }
}
