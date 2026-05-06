package kr.echoturtle.monolithicapp.iot.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;

/**
 * IoT 전용 비동기 스레드 풀 설정.
 *
 * <p>MQTT subscriber thread / @Async worker thread / Hikari connection pool 3층 분리.
 * {@code iotWorkerExecutor} 를 별도 Bean 으로 등록하여 기존 {@code settlement-} 풀과 격리한다.</p>
 *
 * <p>풀 파라미터 결정 근거:</p>
 * <ul>
 *   <li>core 4 / max 8: p99 200 msg/s × 평균 처리시간 30ms = 동시 처리 6 thread 필요. 8 cap.</li>
 *   <li>queue 1,000: 5초 분량 buffer (200 msg/s × 5s). 초과 시 CallerRunsPolicy 로 backpressure.</li>
 *   <li>{@link ThreadPoolExecutor.CallerRunsPolicy}: queue 폭증 시 메시지를 버리지 않고 subscriber thread 가
 *       직접 처리 → EMQX QoS 1 retry 와 협동.</li>
 * </ul>
 *
 * @since 2026-05
 */
@Configuration
public class IotAsyncConfig {

    private static final int CORE_POOL_SIZE = 4;
    private static final int MAX_POOL_SIZE = 8;
    private static final int QUEUE_CAPACITY = 1_000;
    private static final String THREAD_NAME_PREFIX = "iot-worker-";

    /**
     * IoT 이벤트 처리 전용 {@link ThreadPoolTaskExecutor} Bean 을 생성한다.
     *
     * @return 초기화된 IoT 전용 Executor
     * @since 2026-05
     */
    @Bean(name = "iotWorkerExecutor")
    public Executor iotWorkerExecutor() {
        final ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(CORE_POOL_SIZE);
        executor.setMaxPoolSize(MAX_POOL_SIZE);
        executor.setQueueCapacity(QUEUE_CAPACITY);
        executor.setThreadNamePrefix(THREAD_NAME_PREFIX);
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        executor.initialize();
        return executor;
    }
}
