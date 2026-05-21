package kr.echoturtle.robotcollection.error;

import kr.echoturtle.common.web.ErrorCode;
import org.springframework.http.HttpStatus;

/**
 * robot-collection-service 도메인 에러 코드 열거형 (prefix: {@code RCL_}).
 *
 * <p>각 상수는 HTTP 상태 코드와 1:1 매핑된다.
 * {@link kr.echoturtle.common.web.BusinessException}에 담겨
 * {@code GlobalExceptionHandler}에 의해 RFC 9457 ProblemDetail 형식으로 변환된다.</p>
 *
 * @since 2026-05-18
 */
public enum RobotCollectionErrorCode implements ErrorCode {

    /**
     * 요청한 raidId에 해당하는 레이드가 raid_view 에 존재하지 않는다 (HTTP 404).
     */
    RCL_001(HttpStatus.NOT_FOUND, "RCL_001", "존재하지 않는 레이드입니다."),

    /**
     * 요청한 조건에 해당하는 히트맵 타일 데이터가 없다 (HTTP 404).
     */
    RCL_003(HttpStatus.NOT_FOUND, "RCL_003", "히트맵 데이터가 존재하지 않습니다.");

    private final HttpStatus httpStatus;
    private final String errorCode;
    private final String errorMessage;

    RobotCollectionErrorCode(
            final HttpStatus httpStatus,
            final String errorCode,
            final String errorMessage) {
        this.httpStatus = httpStatus;
        this.errorCode = errorCode;
        this.errorMessage = errorMessage;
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
     * 도메인 prefix + 3자리 번호 형식의 코드를 반환한다.
     *
     * @return 도메인 코드 문자열 (예: RCL_001)
     */
    @Override
    public String code() {
        return this.errorCode;
    }

    /**
     * 사용자에게 노출 가능한 한글 메시지를 반환한다.
     *
     * @return 한글 메시지
     */
    @Override
    public String message() {
        return this.errorMessage;
    }
}
