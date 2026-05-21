package kr.echoturtle.user.application;

import kr.echoturtle.common.web.ErrorCode;
import org.springframework.http.HttpStatus;

/**
 * User 도메인 에러 코드 열거형.
 *
 * <p>ErrorCode 인터페이스를 구현하여 GlobalExceptionHandler가
 * RFC 9457 ProblemDetail로 변환한다.</p>
 *
 * @since 2026-05-10
 */
public enum UserErrorCode implements ErrorCode {

    USER_NOT_FOUND(HttpStatus.NOT_FOUND, "USER_001", "사용자를 찾을 수 없습니다."),
    ALREADY_REGISTERED(HttpStatus.CONFLICT, "USER_002", "이미 소셜 로그인이 완료된 사용자입니다."),
    OAUTH_LINK_ALREADY_EXISTS(HttpStatus.CONFLICT, "USER_003", "이미 연결된 소셜 계정입니다."),
    NICKNAME_REQUIRED(HttpStatus.BAD_REQUEST, "USER_004", "닉네임을 입력해주세요."),
    INVALID_ACCOUNT_STATE(HttpStatus.BAD_REQUEST, "USER_005", "현재 계정 상태에서 수행할 수 없는 작업입니다."),
    EMAIL_REQUIRED(HttpStatus.BAD_REQUEST, "USER_006", "이메일이 필요합니다. provider 가 email 동의를 제공하지 않았습니다."),
    NICKNAME_DUPLICATED(HttpStatus.CONFLICT, "USER_007", "이미 사용 중인 닉네임입니다."),
    NICKNAME_INVALID_FORMAT(HttpStatus.BAD_REQUEST, "USER_008", "닉네임 형식이 올바르지 않습니다. 한글·영문·숫자 2~10자로 입력해주세요."),
    INVALID_SORT_FIELD(HttpStatus.BAD_REQUEST, "USER_009", "허용되지 않은 sort 필드입니다. 허용 필드: createdAt, nickname, email"),
    GUEST_CANNOT_WITHDRAW(HttpStatus.FORBIDDEN, "USER_010", "게스트 계정은 탈퇴할 수 없습니다.");

    private final HttpStatus status;
    private final String code;
    private final String message;

    UserErrorCode(HttpStatus status, String code, String message) {
        this.status = status;
        this.code = code;
        this.message = message;
    }

    @Override
    public HttpStatus status() {
        return this.status;
    }

    @Override
    public String code() {
        return this.code;
    }

    @Override
    public String message() {
        return this.message;
    }
}
