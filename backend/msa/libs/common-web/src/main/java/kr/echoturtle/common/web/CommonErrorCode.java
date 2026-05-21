package kr.echoturtle.common.web;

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

    /** 요청 파라미터 타입 변환 실패 (UUID 형식 오류, 숫자 파라미터에 문자열 입력 등). */
    TYPE_MISMATCH(HttpStatus.BAD_REQUEST, "COMMON_004", "잘못된 파라미터 타입입니다"),

    /** 요청한 리소스를 찾을 수 없음 (매핑되지 않은 URL, 정적 리소스 미발견 등). */
    NOT_FOUND(HttpStatus.NOT_FOUND, "COMMON_404", "리소스를 찾을 수 없습니다"),

    /** 허용되지 않은 HTTP 메서드로 매핑된 엔드포인트를 호출. */
    METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "COMMON_405", "허용되지 않은 HTTP 메서드입니다"),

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
