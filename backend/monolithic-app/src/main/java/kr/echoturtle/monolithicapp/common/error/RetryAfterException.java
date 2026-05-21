package kr.echoturtle.monolithicapp.common.error;

/**
 * {@code Retry-After} 헤더를 응답에 포함해야 하는 예외를 식별하는 마커 인터페이스.
 *
 * <p>이 인터페이스를 구현한 예외는 {@code GlobalExceptionHandler}가 응답에
 * {@code Retry-After} 헤더를 자동으로 부착한다.</p>
 *
 * @since 2026-04-28
 */
public interface RetryAfterException {

    /**
     * 클라이언트가 재시도하기 전 대기해야 할 시간(초)을 반환한다.
     *
     * @return 대기 시간 (초, 양수)
     */
    int getRetryAfterSeconds();
}
