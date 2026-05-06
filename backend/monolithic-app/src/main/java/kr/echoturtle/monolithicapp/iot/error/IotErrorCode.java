package kr.echoturtle.monolithicapp.iot.error;

import kr.echoturtle.monolithicapp.common.error.ErrorCode;
import org.springframework.http.HttpStatus;

/**
 * IoT 도메인 에러 코드 정의.
 *
 * <p>코드 체계: IOT_001 ~ IOT_099</p>
 *
 * @since 2026-05
 */
public enum IotErrorCode implements ErrorCode {

    /** MQTT topic 이 지원하지 않는 형식이거나 4-tier 계층 검증에 실패함. */
    MQTT_TOPIC_UNSUPPORTED(HttpStatus.BAD_REQUEST, "IOT_001", "지원하지 않는 MQTT topic 형식입니다"),

    /** MQTT payload 역직렬화 또는 bean validation 에 실패함. */
    MQTT_PAYLOAD_INVALID(HttpStatus.BAD_REQUEST, "IOT_002", "유효하지 않은 MQTT payload 입니다");

    private final HttpStatus httpStatus;
    private final String code;
    private final String message;

    IotErrorCode(final HttpStatus httpStatus, final String code, final String message) {
        this.httpStatus = httpStatus;
        this.code = code;
        this.message = message;
    }

    /**
     * HTTP 상태 코드를 반환한다.
     *
     * @return HTTP 상태
     */
    @Override
    public HttpStatus status() {
        return this.httpStatus;
    }

    /**
     * 도메인 에러 코드 문자열을 반환한다.
     *
     * @return IOT_NNN 형식의 코드
     */
    @Override
    public String code() {
        return this.code;
    }

    /**
     * 사용자에게 노출 가능한 한글 메시지를 반환한다.
     *
     * @return 한글 메시지
     */
    @Override
    public String message() {
        return this.message;
    }
}
