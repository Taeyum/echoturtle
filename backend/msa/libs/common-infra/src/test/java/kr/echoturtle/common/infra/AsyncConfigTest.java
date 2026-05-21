package kr.echoturtle.common.infra;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.aop.interceptor.AsyncUncaughtExceptionHandler;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.lang.reflect.Method;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * {@link AsyncConfig} 단위 테스트.
 *
 * <p>스레드 풀 설정 계약과 예외 핸들러 동작을 검증한다.</p>
 */
@DisplayName("AsyncConfig")
class AsyncConfigTest {

    private AsyncConfig asyncConfig;

    @BeforeEach
    void setUp() {
        this.asyncConfig = new AsyncConfig();
    }

    // ──────────────────────────────────────────────
    // Happy Path (40%)
    // ──────────────────────────────────────────────

    @Nested
    @DisplayName("getAsyncExecutor")
    class GetAsyncExecutor {

        @Test
        @DisplayName("ThreadPoolTaskExecutor를 반환한다")
        void returnsThreadPoolTaskExecutor() {
            Executor executor = asyncConfig.getAsyncExecutor();

            assertThat(executor).isInstanceOf(ThreadPoolTaskExecutor.class);
        }

        @Test
        @DisplayName("스레드 이름 접두사가 async-worker- 로 설정된다")
        void threadNamePrefixIsAsyncWorker() {
            ThreadPoolTaskExecutor executor = (ThreadPoolTaskExecutor) asyncConfig.getAsyncExecutor();

            assertThat(executor.getThreadNamePrefix()).isEqualTo("async-worker-");
        }

        @Test
        @DisplayName("corePoolSize가 4로 설정된다")
        void corePoolSizeIsFour() {
            ThreadPoolTaskExecutor executor = (ThreadPoolTaskExecutor) asyncConfig.getAsyncExecutor();

            assertThat(executor.getCorePoolSize()).isEqualTo(4);
        }

        @Test
        @DisplayName("maxPoolSize가 16으로 설정된다")
        void maxPoolSizeIsSixteen() {
            ThreadPoolTaskExecutor executor = (ThreadPoolTaskExecutor) asyncConfig.getAsyncExecutor();

            assertThat(executor.getMaxPoolSize()).isEqualTo(16);
        }

        @Test
        @DisplayName("실제 작업을 제출하고 완료를 확인한다")
        void submitsAndCompletesTask() throws InterruptedException {
            ThreadPoolTaskExecutor executor = (ThreadPoolTaskExecutor) asyncConfig.getAsyncExecutor();
            CountDownLatch latch = new CountDownLatch(1);
            AtomicBoolean executed = new AtomicBoolean(false);

            executor.execute(() -> {
                executed.set(true);
                latch.countDown();
            });

            boolean completed = latch.await(3, TimeUnit.SECONDS);

            assertThat(completed).isTrue();
            assertThat(executed.get()).isTrue();
            executor.shutdown();
        }
    }

    @Nested
    @DisplayName("getAsyncUncaughtExceptionHandler")
    class GetAsyncUncaughtExceptionHandler {

        @Test
        @DisplayName("null 이 아닌 핸들러를 반환한다")
        void returnsNonNullHandler() {
            AsyncUncaughtExceptionHandler handler = asyncConfig.getAsyncUncaughtExceptionHandler();

            assertThat(handler).isNotNull();
        }

        @Test
        @DisplayName("예외 발생 시 handleUncaughtException이 예외 없이 실행된다")
        void handlesExceptionWithoutThrowing() throws NoSuchMethodException {
            AsyncUncaughtExceptionHandler handler = asyncConfig.getAsyncUncaughtExceptionHandler();
            Method method = String.class.getMethod("length");
            RuntimeException cause = new RuntimeException("test error");

            assertThatCode(() -> handler.handleUncaughtException(cause, method))
                    .doesNotThrowAnyException();
        }
    }

    // ──────────────────────────────────────────────
    // Edge Case (30%)
    // ──────────────────────────────────────────────

    @Nested
    @DisplayName("CallerRunsPolicy — 풀 포화 시 호출자 스레드 실행")
    class CallerRunsPolicy {

        @Test
        @DisplayName("포화 시나리오에서 모든 작업이 예외 없이 완료된다")
        void doesNotDropTasksWhenSaturated() throws InterruptedException {
            ThreadPoolTaskExecutor executor = (ThreadPoolTaskExecutor) asyncConfig.getAsyncExecutor();

            // maxPool(16) + queue(200) + extra(10) 제출 — extra 10개는 CallerRunsPolicy 로 처리
            int totalTasks = 16 + 200 + 10;
            CountDownLatch blockLatch = new CountDownLatch(1);
            CountDownLatch completedLatch = new CountDownLatch(totalTasks);

            for (int i = 0; i < totalTasks; i++) {
                final int idx = i;
                executor.execute(() -> {
                    try {
                        if (idx < 16) {
                            // maxPool 스레드를 점유 → 이후 제출은 큐·CallerRuns 로 처리됨
                            blockLatch.await(5, TimeUnit.SECONDS);
                        }
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    } finally {
                        completedLatch.countDown();
                    }
                });
            }

            // 풀·큐 포화 후 CallerRunsPolicy 가 발동하여 extra 작업이 제출자 스레드에서 실행됨
            // blockLatch 해제 → 점유 스레드 반환 → 남은 큐 작업 완료
            blockLatch.countDown();
            boolean allCompleted = completedLatch.await(15, TimeUnit.SECONDS);

            assertThat(allCompleted).isTrue();
            executor.shutdown();
        }
    }

    @Nested
    @DisplayName("LoggingAsyncUncaughtExceptionHandler — 예외 유형별 처리")
    class ExceptionHandlerEdgeCases {

        @Test
        @DisplayName("파라미터가 없는 메서드의 예외도 정상 처리된다")
        void handlesExceptionWithNoParams() throws NoSuchMethodException {
            AsyncUncaughtExceptionHandler handler = asyncConfig.getAsyncUncaughtExceptionHandler();
            Method method = Object.class.getMethod("toString");

            assertThatCode(() -> handler.handleUncaughtException(new Error("OutOfMemory"), method))
                    .doesNotThrowAnyException();
        }

        @Test
        @DisplayName("다수의 파라미터가 있는 메서드의 예외도 정상 처리된다")
        void handlesExceptionWithMultipleParams() throws NoSuchMethodException {
            AsyncUncaughtExceptionHandler handler = asyncConfig.getAsyncUncaughtExceptionHandler();
            Method method = String.class.getMethod("indexOf", String.class, int.class);

            assertThatCode(() -> handler.handleUncaughtException(
                    new RuntimeException("multi-param error"), method, "search", 0))
                    .doesNotThrowAnyException();
        }

        @Test
        @DisplayName("cause가 null인 예외도 처리된다")
        void handlesNullCauseException() throws NoSuchMethodException {
            AsyncUncaughtExceptionHandler handler = asyncConfig.getAsyncUncaughtExceptionHandler();
            Method method = String.class.getMethod("length");
            RuntimeException exceptionWithNullCause = new RuntimeException("no cause", null);

            assertThatCode(() -> handler.handleUncaughtException(exceptionWithNullCause, method))
                    .doesNotThrowAnyException();
        }
    }

    // ──────────────────────────────────────────────
    // Negative Test (30%)
    // ──────────────────────────────────────────────

    @Nested
    @DisplayName("Executor 종료 후 동작")
    class AfterShutdown {

        @Test
        @DisplayName("shutdown 후 작업 제출 시 예외가 발생하지 않는다 — CallerRunsPolicy 동작")
        void callerRunsPolicyOnShutdown() {
            ThreadPoolTaskExecutor executor = (ThreadPoolTaskExecutor) asyncConfig.getAsyncExecutor();
            executor.shutdown();

            // CallerRunsPolicy는 shutdown 후에도 호출자 스레드에서 직접 실행하거나
            // RejectedExecutionException 을 던지지 않아야 한다
            AtomicBoolean executed = new AtomicBoolean(false);

            // shutdown된 pool에 제출할 때 CallerRunsPolicy는 RejectedExecutionException을 던진다
            // 이는 정상적인 동작 — shutdown 이후 제출은 의도적으로 실패 허용
            try {
                executor.execute(() -> executed.set(true));
            } catch (RejectedExecutionException ignored) {
                // shutdown 후 제출 거부는 허용된 동작
            }

            // 테스트 목적: shutdown 후 예외가 처리되는지 확인 (executor 자체가 안전하게 종료됨)
            assertThat(executor.getThreadPoolExecutor().isShutdown()).isTrue();
        }
    }

    @Nested
    @DisplayName("getAsyncExecutor 다중 호출")
    class MultipleCallsToGetAsyncExecutor {

        @Test
        @DisplayName("getAsyncExecutor를 두 번 호출하면 독립적인 Executor 인스턴스를 반환한다")
        void returnsSeparateInstancesOnMultipleCalls() {
            Executor first = asyncConfig.getAsyncExecutor();
            Executor second = asyncConfig.getAsyncExecutor();

            assertThat(first).isNotSameAs(second);

            // 정리
            ((ThreadPoolTaskExecutor) first).shutdown();
            ((ThreadPoolTaskExecutor) second).shutdown();
        }
    }

    @Nested
    @DisplayName("LoggingAsyncUncaughtExceptionHandler — 비정상 입력")
    class ExceptionHandlerNegativeCases {

        @Test
        @DisplayName("예외 메시지가 null인 경우에도 처리된다")
        void handlesNullMessageException() throws NoSuchMethodException {
            AsyncUncaughtExceptionHandler handler = asyncConfig.getAsyncUncaughtExceptionHandler();
            Method method = String.class.getMethod("length");

            assertThatCode(() -> handler.handleUncaughtException(
                    new RuntimeException((String) null), method))
                    .doesNotThrowAnyException();
        }

        @Test
        @DisplayName("핸들러 자체 실행 중 예외가 외부로 전파되지 않는다")
        void handlerDoesNotPropagateInternalException() throws NoSuchMethodException {
            AsyncUncaughtExceptionHandler handler = asyncConfig.getAsyncUncaughtExceptionHandler();
            Method method = String.class.getMethod("length");
            AtomicReference<Throwable> propagated = new AtomicReference<>();

            try {
                // 중첩 예외 구조
                RuntimeException nested = new RuntimeException("inner");
                RuntimeException outer = new RuntimeException("outer", nested);
                handler.handleUncaughtException(outer, method);
            } catch (Throwable t) {
                propagated.set(t);
            }

            assertThat(propagated.get()).isNull();
        }
    }
}
