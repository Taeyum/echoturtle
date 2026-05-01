package kr.echoturtle.monolithicapp.user.error;

import kr.echoturtle.monolithicapp.common.error.ErrorCode;
import org.springframework.http.HttpStatus;

/**
 * 관리자 사용자 역할 변경 도메인 에러 코드.
 *
 * <p>코드 체계: ADMIN_USER_001 ~ ADMIN_USER_099. 일반 사용자 도메인 에러는
 * {@link UserErrorCode} (USER_NNN) 와 분리하여 관리한다.</p>
 *
 * @since 2026-04-30
 */
public enum UserAdminErrorCode implements ErrorCode {

    /** 자기 자신의 role 을 변경할 수 없음. */
    CANNOT_CHANGE_OWN_ROLE(HttpStatus.FORBIDDEN, "ADMIN_USER_001",
            "자신의 역할은 변경할 수 없습니다"),

    /** GUEST 또는 비등록 사용자의 role 을 변경할 수 없음. */
    CANNOT_CHANGE_GUEST_ROLE(HttpStatus.BAD_REQUEST, "ADMIN_USER_002",
            "GUEST 사용자의 역할은 변경할 수 없습니다"),

    /** 변경하려는 role 이 현재 role 과 동일함 (no-op). */
    SAME_ROLE_NOOP(HttpStatus.CONFLICT, "ADMIN_USER_003",
            "현재 역할과 동일하여 변경하지 않았습니다"),

    /** 대상 사용자가 익명화(탈퇴)됨. */
    TARGET_USER_ANONYMIZED(HttpStatus.GONE, "ADMIN_USER_004",
            "탈퇴한 사용자입니다"),

    /** 마지막 SUPER_ADMIN 강등 시도. */
    CANNOT_REMOVE_LAST_SUPER_ADMIN(HttpStatus.CONFLICT, "ADMIN_USER_005",
            "마지막 SUPER_ADMIN 은 강등할 수 없습니다"),

    /** 변경 대상 사용자가 존재하지 않음. */
    TARGET_USER_NOT_FOUND(HttpStatus.NOT_FOUND, "ADMIN_USER_006",
            "변경 대상 사용자를 찾을 수 없습니다");

    private final HttpStatus httpStatus;
    private final String code;
    private final String message;

    UserAdminErrorCode(final HttpStatus httpStatus, final String code, final String message) {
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
     * @return ADMIN_USER_NNN 형식의 코드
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
