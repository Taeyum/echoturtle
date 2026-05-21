package kr.echoturtle.monolithicapp.common.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.aop.interceptor.AsyncUncaughtExceptionHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.AsyncConfigurer;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.lang.reflect.Method;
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
@Slf4j
@Configuration
public class AsyncConfig implements AsyncConfigurer {

    private static final int CORE_POOL_SIZE = 4;
    private static final int MAX_POOL_SIZE = 16;
    private static final int QUEUE_CAPACITY = 200;
    private static final String THREAD_NAME_PREFIX = "async-worker-";
    private static final int SSE_CORE_POOL_SIZE = 2;
    private static final int SSE_MAX_POOL_SIZE = 8;
    private static final int SSE_QUEUE_CAPACITY = 200;
    private static final String SSE_THREAD_NAME_PREFIX = "sse-stream-";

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

    /**
     * SSE stream relay 전용 {@link ThreadPoolTaskExecutor} Bean 을 생성한다.
     *
     * <p>쓰레기 검출 recorded event 를 SSE 구독자에게 fan-out 하는 작업은
     * 일반 비동기 작업과 분리하여 긴 연결 처리로 인한 worker 점유 영향을 줄인다.</p>
     *
     * <p>거부 정책은 {@link ThreadPoolExecutor.CallerRunsPolicy} 를 사용한다.
     * Phase 1 의 낮은 detection 빈도(약 0.01 evt/s) 에서는 pool 포화 가능성이 사실상 없으므로
     * event 손실({@code AbortPolicy}/{@code DiscardPolicy}) 보다 backpressure 허용을 선택한다.
     * 운영 규모 확장 시 failed-emitter-cleanup + metric 패턴으로 재검토한다.</p>
     *
     * @return 초기화된 SSE 전용 Executor
     * @since 2026-05
     */
    @Bean(name = "sseStreamExecutor")
    public ThreadPoolTaskExecutor sseStreamExecutor() {
        final ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(SSE_CORE_POOL_SIZE);
        executor.setMaxPoolSize(SSE_MAX_POOL_SIZE);
        executor.setQueueCapacity(SSE_QUEUE_CAPACITY);
        executor.setThreadNamePrefix(SSE_THREAD_NAME_PREFIX);
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        executor.initialize();
        return executor;
    }

    /**
     * {@code @Async} 메서드에서 발생한 미처리 예외를 처리하는 핸들러를 반환한다.
     *
     * <p>별도 스레드에서 실행되는 {@code @Async} 메서드는 호출자 스레드로 예외가 전파되지 않는다.
     * 핸들러가 없으면 {@code DataAccessException} 등의 DB 오류가 완전히 무시된다.
     * 본 핸들러는 발생한 예외를 ERROR 레벨로 기록하여 모니터링 시스템이 감지할 수 있도록 한다.</p>
     *
     * @return 비동기 미처리 예외 핸들러
     * @since 2026-05-08
     */
    @Override
    public AsyncUncaughtExceptionHandler getAsyncUncaughtExceptionHandler() {
        return new LoggingAsyncUncaughtExceptionHandler();
    }

    /**
     * {@code @Async} 메서드의 미처리 예외를 ERROR 레벨로 기록하는 핸들러.
     *
     * @since 2026-05-08
     */
    static class LoggingAsyncUncaughtExceptionHandler implements AsyncUncaughtExceptionHandler {

        /**
         * 비동기 메서드 실행 중 발생한 예외를 ERROR 레벨로 기록한다.
         *
         * @param throwable 발생한 예외
         * @param method    예외가 발생한 메서드
         * @param params    메서드 파라미터 값 목록
         */
        @Override
        public void handleUncaughtException(final Throwable throwable, final Method method, final Object... params) {
            log.error("[Async] 비동기 메서드 예외 발생: method={}, params={}", method.getName(), params, throwable);
        }
    }
}
