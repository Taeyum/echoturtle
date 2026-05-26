package kr.echoturtle.monolithicapp.iot.application;

import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.common.error.ErrorCode;

/**
 * 업로드 단계 검증(MIME sniffing / 크기 / 키 형식) 실패 시 던지는 예외.
 *
 * <p>BusinessException 을 상속하여 {@code GlobalExceptionHandler} 가 RFC 9457 ProblemDetail
 * 로 응답하도록 한다. 구체적 HTTP 상태는 {@link kr.echoturtle.monolithicapp.iot.error.IotErrorCode}
 * 에 따라 413 / 415 / 400 으로 결정된다.</p>
 *
 * @since 2026-05
 */
public class MediaValidationException extends BusinessException {

    /**
     * 에러 코드의 기본 메시지로 예외를 생성한다.
     *
     * @param errorCode 도메인 에러 코드 (IOT_012 / IOT_013 / IOT_003 등)
     */
    public MediaValidationException(final ErrorCode errorCode) {
        super(errorCode);
    }

    /**
     * 에러 코드 + 상세 메시지로 예외를 생성한다.
     *
     * @param errorCode     도메인 에러 코드
     * @param detailMessage 로그에 남길 상세 메시지 (검증 실패 사유)
     */
    public MediaValidationException(final ErrorCode errorCode, final String detailMessage) {
        super(errorCode, detailMessage);
    }
}
