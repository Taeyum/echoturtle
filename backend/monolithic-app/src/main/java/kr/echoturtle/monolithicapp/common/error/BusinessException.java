package kr.echoturtle.monolithicapp.common.error;

import lombok.Getter;

/**
 * 모든 도메인 예외의 베이스 RuntimeException — ErrorCode를 강제로 받아 status/code/message를 노출한다.
 *
 * <p>{@code GlobalExceptionHandler}가 본 예외를 RFC 9457 ProblemDetail로 변환하여 응답한다.</p>
 *
 * @since 2026-04-23
 */
@Getter
public class BusinessException extends RuntimeException {

    private final ErrorCode errorCode;

    /**
     * ErrorCode의 기본 메시지를 사용하여 예외를 생성한다.
     *
     * @param errorCode 도메인 에러 코드
     */
    public BusinessException(final ErrorCode errorCode) {
        super(errorCode.message());
        this.errorCode = errorCode;
    }

    /**
     * 상세 메시지를 덮어써서 예외를 생성한다 (로그 상세용).
     *
     * @param errorCode 도메인 에러 코드
     * @param detailMessage 로그에 남길 상세 메시지
     */
    public BusinessException(final ErrorCode errorCode, final String detailMessage) {
        super(detailMessage);
        this.errorCode = errorCode;
    }

    /**
     * 원인 예외와 함께 예외를 생성한다.
     *
     * @param errorCode 도메인 에러 코드
     * @param cause 원인 예외
     */
    public BusinessException(final ErrorCode errorCode, final Throwable cause) {
        super(errorCode.message(), cause);
        this.errorCode = errorCode;
    }
}
