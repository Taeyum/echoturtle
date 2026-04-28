package kr.echoturtle.monolithicapp.notification.application.exception;

import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.common.error.RetryAfterException;

/**
 * 사용자별 요청 빈도 한도 초과 시 발생하는 예외.
 *
 * <p>{@code GlobalExceptionHandler}가 429 ProblemDetail과 {@code Retry-After} 헤더로 변환한다.</p>
 *
 * @since 2026-04-28
 */
public class RateLimitedException extends BusinessException implements RetryAfterException {

    private final int retryAfterSeconds;

    /**
     * 재시도 가능 시간(초)과 함께 예외를 생성한다.
     *
     * @param retryAfterSeconds 현재 윈도우가 만료될 때까지 남은 초
     */
    public RateLimitedException(final int retryAfterSeconds) {
        super(NotificationErrorCode.NOTIF_007);
        this.retryAfterSeconds = retryAfterSeconds;
    }

    /**
     * 재시도 가능 시간(초)을 반환한다.
     *
     * @return 남은 TTL 초
     */
    @Override
    public int getRetryAfterSeconds() {
        return this.retryAfterSeconds;
    }
}
