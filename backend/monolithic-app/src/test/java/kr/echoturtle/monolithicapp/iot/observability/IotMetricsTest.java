package kr.echoturtle.monolithicapp.iot.observability;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * IotMetrics 단위 테스트.
 *
 * <p>SimpleMeterRegistry 를 사용하여 외부 Prometheus 서버 없이 메트릭 등록/증가를 검증한다.</p>
 */
@DisplayName("IotMetrics")
class IotMetricsTest {

    private MeterRegistry registry;
    private ThreadPoolTaskExecutor executor;
    private IotMetrics sut;

    @BeforeEach
    void setUp() {
        this.registry = new SimpleMeterRegistry();
        this.executor = new ThreadPoolTaskExecutor();
        this.executor.setCorePoolSize(2);
        this.executor.setMaxPoolSize(4);
        this.executor.setQueueCapacity(100);
        this.executor.initialize();
        this.sut = new IotMetrics(this.registry, this.executor);
    }

    // ────────────────────────────────────────────────────────
    // Gauge 등록 검증
    // ────────────────────────────────────────────────────────

    @Nested
    @DisplayName("생성자 — Gauge 등록")
    class GaugeRegistration {

        @Test
        @DisplayName("iot_executor_active Gauge 가 MeterRegistry 에 등록된다")
        void constructor_registersExecutorActiveGauge() {
            // when
            final Gauge gauge = registry.find("iot_executor_active").gauge();

            // then
            assertThat(gauge).isNotNull();
        }

        @Test
        @DisplayName("iot_executor_queue_size Gauge 가 MeterRegistry 에 등록된다")
        void constructor_registersExecutorQueueSizeGauge() {
            // when
            final Gauge gauge = registry.find("iot_executor_queue_size").gauge();

            // then
            assertThat(gauge).isNotNull();
        }

        @Test
        @DisplayName("iot_executor_rejected_total Gauge 가 MeterRegistry 에 등록된다")
        void constructor_registersExecutorRejectedGauge() {
            // when
            final Gauge gauge = registry.find("iot_executor_rejected_total").gauge();

            // then
            assertThat(gauge).isNotNull();
        }

        @Test
        @DisplayName("ThreadPoolTaskExecutor 가 아닌 Executor 주입 시 IllegalArgumentException 을 던진다")
        void constructor_nonTaskExecutor_throwsException() {
            // given
            final Executor plainExecutor = command -> command.run();

            // when & then
            assertThatThrownBy(() -> new IotMetrics(registry, plainExecutor))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("ThreadPoolTaskExecutor");
        }
    }

    // ────────────────────────────────────────────────────────
    // Counter 증가 검증
    // ────────────────────────────────────────────────────────

    @Nested
    @DisplayName("incReceived — iot_message_received_total 카운터")
    class IncReceived {

        @Test
        @DisplayName("호출 시 topic 태그와 함께 카운터가 1 증가한다")
        void incReceived_incrementsCounter() {
            // given
            final String topic = "turtle/robot-001/sensor/in";

            // when
            sut.incReceived(topic);

            // then
            final Counter counter = registry.find("iot_message_received_total")
                    .tag("topic", topic).counter();
            assertThat(counter).isNotNull();
            assertThat(counter.count()).isEqualTo(1.0);
        }

        @Test
        @DisplayName("2회 호출 시 카운터가 2가 된다")
        void incReceived_calledTwice_countIsTwo() {
            // given
            final String topic = "turtle/robot-001/sensor/in";

            // when
            sut.incReceived(topic);
            sut.incReceived(topic);

            // then
            final Counter counter = registry.find("iot_message_received_total")
                    .tag("topic", topic).counter();
            assertThat(counter.count()).isEqualTo(2.0);
        }
    }

    @Nested
    @DisplayName("incInvalid — iot_message_invalid_total 카운터")
    class IncInvalid {

        @Test
        @DisplayName("topic 과 reason 태그와 함께 카운터가 1 증가한다")
        void incInvalid_incrementsCounterWithTags() {
            // given
            final String topic = "turtle/robot-001/sensor/in";
            final String reason = "MALFORMED_JSON";

            // when
            sut.incInvalid(topic, reason);

            // then
            final Counter counter = registry.find("iot_message_invalid_total")
                    .tag("topic", topic).tag("reason", reason).counter();
            assertThat(counter).isNotNull();
            assertThat(counter.count()).isEqualTo(1.0);
        }
    }

    @Nested
    @DisplayName("incDropped — iot_message_dropped_total 카운터")
    class IncDropped {

        @Test
        @DisplayName("topic 과 reason 태그와 함께 카운터가 1 증가한다")
        void incDropped_incrementsCounterWithTags() {
            // given
            final String topic = "turtle/robot-001/sensor/in";
            final String reason = "DEDUP";

            // when
            sut.incDropped(topic, reason);

            // then
            final Counter counter = registry.find("iot_message_dropped_total")
                    .tag("topic", topic).tag("reason", reason).counter();
            assertThat(counter).isNotNull();
            assertThat(counter.count()).isEqualTo(1.0);
        }
    }

    @Nested
    @DisplayName("incProcessingFailed — iot_processing_failed_total 카운터")
    class IncProcessingFailed {

        @Test
        @DisplayName("topic 과 stage 태그와 함께 카운터가 1 증가한다")
        void incProcessingFailed_incrementsCounterWithTags() {
            // given
            final String topic = "turtle/robot-001/sensor/in";
            final String stage = "transport";

            // when
            sut.incProcessingFailed(topic, stage);

            // then
            final Counter counter = registry.find("iot_processing_failed_total")
                    .tag("topic", topic).tag("stage", stage).counter();
            assertThat(counter).isNotNull();
            assertThat(counter.count()).isEqualTo(1.0);
        }
    }

    @Nested
    @DisplayName("incDedup — iot_event_dedup_total 카운터")
    class IncDedup {

        @Test
        @DisplayName("topic 태그와 함께 카운터가 1 증가한다")
        void incDedup_incrementsCounter() {
            // given
            final String topic = "turtle/robot-001/sensor/in";

            // when
            sut.incDedup(topic);

            // then
            final Counter counter = registry.find("iot_event_dedup_total")
                    .tag("topic", topic).counter();
            assertThat(counter).isNotNull();
            assertThat(counter.count()).isEqualTo(1.0);
        }
    }

    @Nested
    @DisplayName("incStale — iot_event_stale_total 카운터")
    class IncStale {

        @Test
        @DisplayName("topic 태그와 함께 카운터가 1 증가한다")
        void incStale_incrementsCounter() {
            // given
            final String topic = "turtle/robot-001/pose/in";

            // when
            sut.incStale(topic);

            // then
            final Counter counter = registry.find("iot_event_stale_total")
                    .tag("topic", topic).counter();
            assertThat(counter).isNotNull();
            assertThat(counter.count()).isEqualTo(1.0);
        }
    }

    @Nested
    @DisplayName("incMqttDisconnect — mqtt_disconnects_total 카운터")
    class IncMqttDisconnect {

        @Test
        @DisplayName("카운터가 1 증가한다")
        void incMqttDisconnect_incrementsCounter() {
            // when
            sut.incMqttDisconnect();

            // then
            final Counter counter = registry.find("mqtt_disconnects_total").counter();
            assertThat(counter).isNotNull();
            assertThat(counter.count()).isEqualTo(1.0);
        }
    }

    @Nested
    @DisplayName("incExecutorRejected — Gauge rejected count 증가")
    class IncExecutorRejected {

        @Test
        @DisplayName("호출 시 iot_executor_rejected_total Gauge 값이 1 증가한다")
        void incExecutorRejected_incrementsGauge() {
            // when
            sut.incExecutorRejected();

            // then
            final Gauge gauge = registry.find("iot_executor_rejected_total").gauge();
            assertThat(gauge).isNotNull();
            assertThat(gauge.value()).isEqualTo(1.0);
        }

        @Test
        @DisplayName("3회 호출 시 Gauge 값이 3.0이 된다")
        void incExecutorRejected_calledThreeTimes_gaugeIsThree() {
            // when
            sut.incExecutorRejected();
            sut.incExecutorRejected();
            sut.incExecutorRejected();

            // then
            final Gauge gauge = registry.find("iot_executor_rejected_total").gauge();
            assertThat(gauge.value()).isEqualTo(3.0);
        }
    }

    // ────────────────────────────────────────────────────────
    // Edge Case — 서로 다른 태그 조합은 독립 카운터
    // ────────────────────────────────────────────────────────

    @Nested
    @DisplayName("태그 격리 — 다른 topic 은 독립 카운터")
    class TagIsolation {

        @Test
        @DisplayName("서로 다른 topic 에 대해 카운터가 독립적으로 관리된다")
        void incReceived_differentTopics_independentCounters() {
            // given
            final String topicA = "turtle/robot-001/sensor/in";
            final String topicB = "turtle/robot-002/pose/in";

            // when
            sut.incReceived(topicA);
            sut.incReceived(topicA);
            sut.incReceived(topicB);

            // then
            assertThat(registry.find("iot_message_received_total").tag("topic", topicA)
                    .counter().count()).isEqualTo(2.0);
            assertThat(registry.find("iot_message_received_total").tag("topic", topicB)
                    .counter().count()).isEqualTo(1.0);
        }
    }
}
