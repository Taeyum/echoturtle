package kr.echoturtle.monolithicapp.user.error;

import kr.echoturtle.monolithicapp.common.error.ErrorCode;
import org.springframework.http.HttpStatus;

/**
 * 사용자 도메인 에러 코드 정의.
 *
 * <p>코드 체계: USER_001 ~ USER_099</p>
 *
 * @since 2026-04-23
 */
public enum UserErrorCode implements ErrorCode {

    /** 사용자를 찾을 수 없음. */
    USER_NOT_FOUND(HttpStatus.NOT_FOUND, "USER_001", "사용자를 찾을 수 없습니다"),

    /** 이미 존재하는 이메일 또는 게스트 ID. */
    ALREADY_EXISTS(HttpStatus.CONFLICT, "USER_002", "이미 존재하는 사용자입니다"),

    /** 이미 등록 회원으로 전환된 사용자. */
    ALREADY_REGISTERED(HttpStatus.CONFLICT, "USER_003", "이미 등록된 회원입니다"),

    /** guestId 형식이 유효하지 않음. */
    INVALID_GUEST_ID_FORMAT(HttpStatus.BAD_REQUEST, "USER_004", "유효하지 않은 게스트 ID 형식입니다"),

    NICKNAME_DUPLICATED(HttpStatus.CONFLICT, "NICKNAME_DUPLICATED", "Nickname is already in use"),

    NICKNAME_INVALID_FORMAT(HttpStatus.BAD_REQUEST, "NICKNAME_INVALID_FORMAT", "Nickname format is invalid"),

    /** 익명화(탈퇴)된 사용자. */
    ANONYMIZED(HttpStatus.GONE, "USER_005", "탈퇴한 사용자입니다");

    private final HttpStatus httpStatus;
    private final String code;
    private final String message;

    UserErrorCode(final HttpStatus httpStatus, final String code, final String message) {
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
     * @return USER_NNN 형식의 코드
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
