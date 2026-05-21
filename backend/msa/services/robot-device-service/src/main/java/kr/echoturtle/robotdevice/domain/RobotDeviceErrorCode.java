package kr.echoturtle.robotdevice.domain;

import kr.echoturtle.common.web.ErrorCode;
import org.springframework.http.HttpStatus;

/**
 * 로봇 디바이스 도메인 에러 코드 정의.
 *
 * <p>코드 체계: RDE_001 ~ RDE_099</p>
 *
 * @since 2026-05-10
 */
public enum RobotDeviceErrorCode implements ErrorCode {

    /** 요청한 로봇 디바이스를 찾을 수 없음. */
    DEVICE_NOT_FOUND(HttpStatus.NOT_FOUND, "RDE_001", "로봇 디바이스를 찾을 수 없습니다"),

    /** 로봇 디바이스가 오프라인 상태이므로 작업 수행 불가. */
    DEVICE_OFFLINE(HttpStatus.CONFLICT, "RDE_002", "로봇 디바이스가 오프라인 상태입니다"),

    /** 중복된 로봇 코드. */
    DUPLICATE_ROBOT_CODE(HttpStatus.CONFLICT, "RDE_003", "이미 등록된 로봇 코드입니다"),

    /** 중복된 시리얼 번호. */
    DUPLICATE_SERIAL_NUMBER(HttpStatus.CONFLICT, "RDE_004", "이미 등록된 시리얼 번호입니다"),

    /** 지원하지 않는 로봇 명령 유형. */
    UNSUPPORTED_COMMAND(HttpStatus.BAD_REQUEST, "RDE_005", "지원하지 않는 로봇 명령 유형입니다"),

    /** 필수 명령 파라미터 누락. */
    MISSING_COMMAND_PARAMS(HttpStatus.BAD_REQUEST, "RDE_006", "명령 실행에 필요한 파라미터가 누락되었습니다"),

    /** 수동 제어 속도 값이 허용 범위를 초과함. */
    INVALID_SPEED_VALUE(HttpStatus.BAD_REQUEST, "RDE_007", "속도 값이 허용 범위를 초과하였습니다 — [-1.0, 1.0]");

    private final HttpStatus httpStatus;
    private final String code;
    private final String message;

    RobotDeviceErrorCode(final HttpStatus httpStatus, final String code, final String message) {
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
     * @return RDE_NNN 형식의 코드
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
