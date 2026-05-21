package kr.echoturtle.monolithicapp.notification.infrastructure.config;

import io.micrometer.context.ContextRegistry;
import io.micrometer.context.integration.Slf4jThreadLocalAccessor;
import jakarta.annotation.PostConstruct;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.support.ContextPropagatingTaskDecorator;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.ThreadPoolExecutor;

/**
 * 알림 도메인 전용 비동기 executor 설정.
 *
 * <p>{@link ContextPropagatingTaskDecorator}를 적용하여 AFTER_COMMIT 후속 비동기 분기에서
 * MDC, Observation, SecurityContext 등 호출자 컨텍스트가 워커 스레드로 전파된다.</p>
 *
 * @since 2026-04-28
 */
@Configuration
public class NotificationAsyncConfig {

    /**
     * MDC 전파를 위해 {@link Slf4jThreadLocalAccessor}를 전역 {@link ContextRegistry}에 등록한다.
     *
     * <p>idempotent 등록이므로 이미 등록된 경우 중복 등록되지 않는다.</p>
     */
    @PostConstruct
    public void registerMdcAccessor() {
        ContextRegistry.getInstance().registerThreadLocalAccessor(new Slf4jThreadLocalAccessor());
    }

    private static final int CREATION_CORE_SIZE = 4;
    private static final int CREATION_MAX_SIZE = 8;
    private static final int CREATION_QUEUE_CAPACITY = 200;
    private static final String CREATION_THREAD_PREFIX = "notif-create-";

    private static final int WEB_PUSH_CORE_SIZE = 2;
    private static final int WEB_PUSH_MAX_SIZE = 4;
    private static final int WEB_PUSH_QUEUE_CAPACITY = 100;
    private static final String WEB_PUSH_THREAD_PREFIX = "notif-push-";

    /**
     * AFTER_COMMIT 후속 비동기 처리에서 호출자의 컨텍스트를 보존하는 알림 전용 executor 를 제공한다.
     *
     * @return MDC·Observation 컨텍스트가 전파되는 {@link ThreadPoolTaskExecutor}
     * @since 2026-04-28
     */
    @Bean("notificationCreationExecutor")
    public ThreadPoolTaskExecutor notificationCreationExecutor() {
        final ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(CREATION_CORE_SIZE);
        executor.setMaxPoolSize(CREATION_MAX_SIZE);
        executor.setQueueCapacity(CREATION_QUEUE_CAPACITY);
        executor.setThreadNamePrefix(CREATION_THREAD_PREFIX);
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        executor.setTaskDecorator(new ContextPropagatingTaskDecorator());
        executor.initialize();
        return executor;
    }

    /**
     * Web Push 비동기 전송 처리에서 호출자의 컨텍스트를 보존하는 알림 전용 executor 를 제공한다.
     *
     * <p>현재 사용되지 않는 placeholder Bean 이다. Web Push 기능 구현 시 이 Bean 을 주입하여 사용한다.</p>
     *
     * @return MDC·Observation 컨텍스트가 전파되는 {@link ThreadPoolTaskExecutor}
     * @since 2026-04-28
     */
    @Bean("notificationWebPushExecutor")
    public ThreadPoolTaskExecutor notificationWebPushExecutor() {
        final ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(WEB_PUSH_CORE_SIZE);
        executor.setMaxPoolSize(WEB_PUSH_MAX_SIZE);
        executor.setQueueCapacity(WEB_PUSH_QUEUE_CAPACITY);
        executor.setThreadNamePrefix(WEB_PUSH_THREAD_PREFIX);
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        executor.setTaskDecorator(new ContextPropagatingTaskDecorator());
        executor.initialize();
        return executor;
    }
}
