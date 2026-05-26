package kr.echoturtle.monolithicapp.iot.application;

import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.iot.error.IotErrorCode;

/**
 * 로컬 디스크에서 IoT 미디어 파일을 찾을 수 없을 때 던지는 예외.
 *
 * <p>BusinessException 을 상속하여 {@code GlobalExceptionHandler} 가 RFC 9457 ProblemDetail
 * (HTTP 404, code {@code IOT_006}) 로 응답하도록 한다.</p>
 *
 * @since 2026-05
 */
public class MediaNotFoundException extends BusinessException {

    /**
     * 누락된 objectKey 를 상세 메시지에 포함하여 예외를 생성한다.
     *
     * @param objectKey 디스크 base 디렉토리 기준 상대경로 키
     */
    public MediaNotFoundException(final String objectKey) {
        super(IotErrorCode.IOT_MEDIA_OBJECT_NOT_FOUND, "IoT 미디어를 찾을 수 없음 — key=" + objectKey);
    }
}
