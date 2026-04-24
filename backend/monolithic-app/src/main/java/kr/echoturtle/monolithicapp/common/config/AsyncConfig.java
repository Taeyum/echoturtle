package kr.echoturtle.monolithicapp.common.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.AsyncConfigurer;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;

/**
 * 비동기 실행 스레드 풀 설정.
 *
 * <p>{@code @EnableAsync}만 선언하면 Spring은 {@code SimpleAsyncTaskExecutor}를 기본으로 사용한다.
 * {@code SimpleAsyncTaskExecutor}는 요청마다 새 스레드를 생성하므로 대량 이벤트 처리 시
 * 스레드가 무제한으로 생성될 위험이 있다. 본 설정은 고정 풀 크기로 이를 방지한다.</p>
 *
 * <p>풀 파라미터 결정 근거:</p>
 * <ul>
 *   <li>{@code corePoolSize=4}: 상시 대기 스레드. CPU 바운드 작업이 아닌 I/O 바운드(DB 쓰기)이므로
 *       코어 수(≈2)보다 크게 설정한다.</li>
 *   <li>{@code maxPoolSize=16}: 대기열 포화 시 최대 확장 크기. HikariCP maximumPoolSize와
 *       균형을 맞춰 커넥션 고갈을 방지한다.</li>
 *   <li>{@code queueCapacity=200}: 큐 포화 전까지 요청을 버퍼링한다. 레이드 완료 이벤트는
 *       단발성이므로 200은 충분한 여유다.</li>
 *   <li>{@code CallerRunsPolicy}: 풀·큐가 모두 포화되면 호출자 스레드에서 직접 실행하여
 *       요청을 유실하지 않는다.</li>
 * </ul>
 *
 * @since 2026-04-23
 */
@Configuration
public class AsyncConfig implements AsyncConfigurer {

    private static final int CORE_POOL_SIZE = 4;
    private static final int MAX_POOL_SIZE = 16;
    private static final int QUEUE_CAPACITY = 200;
    private static final String THREAD_NAME_PREFIX = "settlement-";

    /**
     * 비동기 처리에 사용할 {@link ThreadPoolTaskExecutor}를 생성하여 반환한다.
     *
     * <p>{@link ThreadPoolExecutor.CallerRunsPolicy}를 거부 정책으로 설정하여
     * 풀과 큐가 모두 포화된 경우에도 작업을 유실하지 않는다.</p>
     *
     * @return 초기화된 {@link ThreadPoolTaskExecutor}
     * @since 2026-04-23
     */
    @Override
    public Executor getAsyncExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(CORE_POOL_SIZE);
        executor.setMaxPoolSize(MAX_POOL_SIZE);
        executor.setQueueCapacity(QUEUE_CAPACITY);
        executor.setThreadNamePrefix(THREAD_NAME_PREFIX);
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        executor.initialize();
        return executor;
    }
}
