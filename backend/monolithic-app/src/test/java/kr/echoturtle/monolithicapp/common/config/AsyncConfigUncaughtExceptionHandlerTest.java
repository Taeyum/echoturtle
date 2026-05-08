package kr.echoturtle.monolithicapp.common.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.aop.interceptor.AsyncUncaughtExceptionHandler;

import java.lang.reflect.Method;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * {@link AsyncConfig#getAsyncUncaughtExceptionHandler()} 단위 테스트.
 *
 * <p>비동기 메서드에서 발생한 미처리 예외가 핸들러에 전달될 때
 * 핸들러가 예외를 삼키고 자체 예외를 던지지 않는다는 계약을 검증한다.</p>
 *
 * @since 2026-05-08
 */
@DisplayName("AsyncConfig 비동기 예외 핸들러 단위 테스트")
class AsyncConfigUncaughtExceptionHandlerTest {

    private final AsyncConfig asyncConfig = new AsyncConfig();

    // 메서드 리플렉션용 파라미터 타입 배열
    private static final Class<?>[] UUID_PARAM = {UUID.class};

    @Nested
    @DisplayName("getAsyncUncaughtExceptionHandler")
    class GetAsyncUncaughtExceptionHandler {

        @Test
        @DisplayName("핸들러가 null이 아닌 인스턴스를 반환한다")
        void returnsNonNullHandler() {
            // When
            final AsyncUncaughtExceptionHandler handler = asyncConfig.getAsyncUncaughtExceptionHandler();

            // Then
            assertThat(handler).isNotNull();
        }
    }

    @Nested
    @DisplayName("handleUncaughtException — 예외를 삼키고 자체 예외를 던지지 않는다")
    class HandleUncaughtException {

        @Test
        @DisplayName("RuntimeException 발생 시 예외를 던지지 않고 로그를 기록한다")
        void happyPath_handlesRuntimeExceptionWithoutThrowing() throws NoSuchMethodException {
            // Given
            final AsyncUncaughtExceptionHandler handler = asyncConfig.getAsyncUncaughtExceptionHandler();
            final Method method = SampleAsync.class.getDeclaredMethod("sampleMethod", UUID_PARAM);
            final RuntimeException cause = new RuntimeException("DB connection failed");

            // When & Then — 핸들러가 예외를 삼키고 자체 예외를 던지지 않는다
            assertThatCode(() -> handler.handleUncaughtException(cause, method, UUID.randomUUID()))
                    .doesNotThrowAnyException();
        }

        @Test
        @DisplayName("DataAccessException 발생 시 예외를 던지지 않고 로그를 기록한다")
        void handlesDataAccessExceptionWithoutThrowing() throws NoSuchMethodException {
            // Given
            final AsyncUncaughtExceptionHandler handler = asyncConfig.getAsyncUncaughtExceptionHandler();
            final Method method = SampleAsync.class.getDeclaredMethod("sampleMethod", UUID_PARAM);
            final org.springframework.dao.DataAccessException cause =
                    new org.springframework.dao.QueryTimeoutException("timeout");

            // When & Then
            assertThatCode(() -> handler.handleUncaughtException(cause, method, UUID.randomUUID()))
                    .doesNotThrowAnyException();
        }

        @Test
        @DisplayName("params 배열이 비어있어도 예외를 던지지 않는다")
        void edgeCase_handlesEmptyParamsWithoutThrowing() throws NoSuchMethodException {
            // Given
            final AsyncUncaughtExceptionHandler handler = asyncConfig.getAsyncUncaughtExceptionHandler();
            final Method method = SampleAsync.class.getDeclaredMethod("sampleMethod", UUID_PARAM);
            final RuntimeException cause = new RuntimeException("error");

            // When & Then
            assertThatCode(() -> handler.handleUncaughtException(cause, method))
                    .doesNotThrowAnyException();
        }

        @Test
        @DisplayName("Throwable이 Error 타입이어도 예외를 던지지 않는다")
        void negativeCase_handlesErrorTypeWithoutThrowing() throws NoSuchMethodException {
            // Given
            final AsyncUncaughtExceptionHandler handler = asyncConfig.getAsyncUncaughtExceptionHandler();
            final Method method = SampleAsync.class.getDeclaredMethod("sampleMethod", UUID_PARAM);
            final OutOfMemoryError error = new OutOfMemoryError("heap space");

            // When & Then
            assertThatCode(() -> handler.handleUncaughtException(error, method, UUID.randomUUID()))
                    .doesNotThrowAnyException();
        }
    }

    /** 테스트용 샘플 async 클래스. */
    @SuppressWarnings("unused")
    static class SampleAsync {
        public void sampleMethod(final UUID userId) {
        }
    }
}
