package kr.echoturtle.user.application;

import kr.echoturtle.common.web.ErrorCode;
import org.springframework.http.HttpStatus;

/**
 * 관리자 사용자 관리 도메인 에러 코드 열거형.
 *
 * <p>PATCH /api/v1/admin/users/{userId}/role 권한 변경 API 전용 에러 코드다.
 * GlobalExceptionHandler 가 RFC 9457 ProblemDetail 로 변환한다.</p>
 *
 * @since 2026-05-19
 */
public enum AdminUserErrorCode implements ErrorCode {

    /**
     * 403 — 자신의 역할 변경 시도.
     * actor 와 target 이 동일한 경우 거부한다.
     */
    ADMIN_USER_001(HttpStatus.FORBIDDEN, "ADMIN_USER_001", "자신의 역할은 변경할 수 없습니다."),

    /**
     * 400 — GUEST 사용자 대상 역할 변경 시도.
     * REGISTERED 상태가 아닌 사용자에 대한 역할 변경은 허용하지 않는다.
     */
    ADMIN_USER_002(HttpStatus.BAD_REQUEST, "ADMIN_USER_002", "REGISTERED 상태의 사용자만 역할 변경이 가능합니다."),

    /**
     * 409 — 현재 역할과 동일한 역할로 변경 시도.
     * 멱등하게 처리하지 않으며 명시적 오류로 반환한다.
     */
    ADMIN_USER_003(HttpStatus.CONFLICT, "ADMIN_USER_003", "이미 해당 역할을 보유하고 있습니다."),

    /**
     * 403 — 마지막 SUPER_ADMIN 강등 시도.
     * 활성 SUPER_ADMIN 이 1명인 경우 강등을 거부하여 시스템 잠금을 방지한다.
     */
    ADMIN_USER_004(HttpStatus.FORBIDDEN, "ADMIN_USER_004", "마지막 SUPER_ADMIN 은 변경할 수 없습니다."),

    /**
     * 404 — 대상 사용자 없음.
     */
    ADMIN_USER_006(HttpStatus.NOT_FOUND, "ADMIN_USER_006", "대상 사용자를 찾을 수 없습니다."),

    /**
     * 403 — actor DB 재검증 실패 (role 이 SUPER_ADMIN 이 아님).
     * JWT claim 발급 이후 DB role 이 강등된 경우 거부한다.
     */
    ADMIN_ACTOR_REVALIDATION_FAILED(HttpStatus.FORBIDDEN, "ADMIN_ACTOR_001", "권한 재검증에 실패했습니다. 재로그인 후 시도하세요."),

    /**
     * 500 — auth-service RT revoke 호출 실패.
     * 역할 변경은 commit 되었으나 RT revoke 가 실패한 경우 (Outbox event fallback 동작 중).
     */
    ADMIN_AUTH_001(HttpStatus.INTERNAL_SERVER_ERROR, "ADMIN_AUTH_001", "인증 토큰 폐기 요청에 실패했습니다. 관리자에게 문의하세요.");

    private final HttpStatus status;
    private final String code;
    private final String message;

    AdminUserErrorCode(final HttpStatus status, final String code, final String message) {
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
