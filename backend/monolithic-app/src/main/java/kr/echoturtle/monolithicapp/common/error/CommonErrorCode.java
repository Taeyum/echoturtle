package kr.echoturtle.monolithicapp.common.error;

import org.springframework.http.HttpStatus;

/**
 * 도메인에 귀속되지 않는 공통 에러 코드를 정의한다.
 *
 * <p>특정 도메인 ErrorCode enum 이 적합하지 않은 범용 4xx/5xx 상황에 사용한다.</p>
 *
 * @since 2026-04-26
 */
public enum CommonErrorCode implements ErrorCode {

    /** 인증된 사용자가 해당 리소스에 대한 권한이 없음. */
    FORBIDDEN(HttpStatus.FORBIDDEN, "COMMON_001", "해당 리소스에 접근할 권한이 없습니다"),

    /** 요청 본문 JSON 파싱 실패. */
    MALFORMED_JSON(HttpStatus.BAD_REQUEST, "COMMON_002", "요청 본문 JSON 파싱에 실패했습니다"),

    /** 요청 파라미터 또는 바디 검증 실패. */
    VALIDATION_FAILED(HttpStatus.BAD_REQUEST, "COMMON_003", "요청 검증에 실패했습니다"),

    /** 허용되지 않은 HTTP 메서드로 매핑된 엔드포인트를 호출. */
    METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "COMMON_405", "허용되지 않은 HTTP 메서드입니다"),

    /** 지원하지 않는 미디어 타입으로 요청. */
    UNSUPPORTED_MEDIA_TYPE(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "COMMON_415", "지원하지 않는 미디어 타입입니다"),

    /**
     * 요청 본문 / multipart 파일 크기가 서버 허용치를 초과함.
     *
     * <p>Spring multipart 가 {@code spring.servlet.multipart.max-file-size} 초과 시 던지는
     * {@link org.springframework.web.multipart.MaxUploadSizeExceededException} 를 catch-all 500
     * 으로 마스킹하지 않고 413 Payload Too Large 로 응답할 때 사용한다.</p>
     */
    PAYLOAD_TOO_LARGE(HttpStatus.PAYLOAD_TOO_LARGE, "COMMON_413", "요청 본문 크기가 허용치를 초과합니다"),

    /** 서버 내부 오류. */
    INTERNAL_SERVER_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "COMMON_500", "서버 오류가 발생했습니다");

    private final HttpStatus httpStatus;
    private final String code;
    private final String message;

    CommonErrorCode(final HttpStatus httpStatus, final String code, final String message) {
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
     * @return COMMON_NNN 형식의 코드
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
