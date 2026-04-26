package kr.echoturtle.monolithicapp.robotcollection.error;

import kr.echoturtle.monolithicapp.common.error.ErrorCode;
import org.springframework.http.HttpStatus;

/**
 * 수거 이벤트·히트맵 도메인 에러 코드 열거형 (prefix: {@code RCL_}).
 *
 * <p>각 상수는 HTTP 상태 코드와 1:1 매핑된다. {@link kr.echoturtle.monolithicapp.common.error.BusinessException}에
 * 담겨 전역 예외 핸들러에 의해 응답 본문으로 변환된다.</p>
 *
 * @since 2026-04-23
 */
public enum RobotCollectionErrorCode implements ErrorCode {

    /**
     * 요청한 raidId에 해당하는 레이드가 존재하지 않는다 (HTTP 404).
     */
    RCL_001(HttpStatus.NOT_FOUND, "RCL_001", "존재하지 않는 레이드입니다."),

    /**
     * bbox 쿼리 파라미터가 {@code minLng,minLat,maxLng,maxLat} 형식을 따르지 않는다 (HTTP 400).
     *
     * <p>query parameter 형식 위반은 {@link HttpStatus#BAD_REQUEST}로 응답한다.
     * limit 범위 초과 등 다른 형식 카테고리 위반과 동일하게 분류한다.
     */
    RCL_002(HttpStatus.BAD_REQUEST, "RCL_002", "올바르지 않은 bbox 형식입니다."),

    /**
     * 요청한 조건(raidId·날짜·유형 조합)에 해당하는 히트맵 타일이 없다 (HTTP 404).
     */
    RCL_003(HttpStatus.NOT_FOUND, "RCL_003", "히트맵 데이터가 존재하지 않습니다."),

    /**
     * {@link kr.echoturtle.monolithicapp.robotcollection.domain.TrashType} 열거값에 없는 쓰레기 유형이 요청되었다 (HTTP 400).
     */
    RCL_004(HttpStatus.BAD_REQUEST, "RCL_004", "지원하지 않는 쓰레기 유형입니다.");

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

    @Override
    public HttpStatus status() {
        return this.httpStatus;
    }

    @Override
    public String code() {
        return this.errorCode;
    }

    @Override
    public String message() {
        return this.errorMessage;
    }
}
