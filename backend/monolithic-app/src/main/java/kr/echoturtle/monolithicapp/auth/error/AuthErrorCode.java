package kr.echoturtle.monolithicapp.auth.error;

import kr.echoturtle.monolithicapp.common.error.ErrorCode;
import org.springframework.http.HttpStatus;

/**
 * 인증/인가 도메인 에러 코드 정의.
 *
 * <p>코드 체계: AUTH_001 ~ AUTH_099, AUTH_GUEST_001 ~ AUTH_GUEST_099, AUTH_PROMOTE_001 ~ AUTH_PROMOTE_099</p>
 *
 * @since 2026-04-23
 */
public enum AuthErrorCode implements ErrorCode {

    /** 요청 파라미터 또는 바디가 유효하지 않음. */
    INVALID_REQUEST(HttpStatus.BAD_REQUEST, "AUTH_001", "요청이 올바르지 않습니다"),

    /** 지원하지 않는 OAuth provider. */
    UNSUPPORTED_PROVIDER(HttpStatus.BAD_REQUEST, "AUTH_002", "지원하지 않는 OAuth provider입니다"),

    /** OAuth 토큰 교환 또는 사용자 정보 조회 실패. */
    OAUTH_EXCHANGE_FAILED(HttpStatus.BAD_GATEWAY, "AUTH_003", "OAuth 인증 처리 중 오류가 발생했습니다"),

    /** OAuth provider가 error 필드를 포함한 응답을 반환한 경우 (invalid_grant 등). */
    OAUTH_PROVIDER_ERROR(HttpStatus.BAD_GATEWAY, "AUTH_014", "OAuth provider가 오류 응답을 반환했습니다"),

    /** 이미 다른 계정에 연결된 OAuth provider. */
    CONFLICT_LINK(HttpStatus.CONFLICT, "AUTH_004", "이미 다른 계정에 연결된 OAuth provider입니다"),

    /** OAuth provider 서비스 일시 불가. */
    OAUTH_PROVIDER_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "AUTH_005", "OAuth provider가 현재 사용 불가 상태입니다"),

    /** Refresh Token 형식 오류. */
    REFRESH_TOKEN_FORMAT(HttpStatus.UNAUTHORIZED, "AUTH_006", "Refresh Token 형식이 올바르지 않습니다"),

    /** Refresh Token 만료. */
    REFRESH_TOKEN_EXPIRED(HttpStatus.UNAUTHORIZED, "AUTH_007", "Refresh Token이 만료되었습니다"),

    /** Refresh Token 서명 오류. */
    REFRESH_TOKEN_SIGNATURE(HttpStatus.UNAUTHORIZED, "AUTH_008", "Refresh Token 서명 검증에 실패했습니다"),

    /** Refresh Token 재사용 감지 (family 탈취 의심). */
    REFRESH_TOKEN_REUSE(HttpStatus.UNAUTHORIZED, "AUTH_REFRESH_REUSE_DETECTED", "Refresh Token 재사용이 감지되었습니다"),

    /** Issuer 불일치 또는 Access Token 만료. */
    TOKEN_INVALID(HttpStatus.UNAUTHORIZED, "AUTH_010", "토큰이 유효하지 않습니다"),

    /** 사용자를 찾을 수 없음. */
    USER_NOT_FOUND(HttpStatus.NOT_FOUND, "AUTH_011", "사용자를 찾을 수 없습니다"),

    /** Access Token 서명 오류. */
    ACCESS_TOKEN_SIGNATURE(HttpStatus.UNAUTHORIZED, "AUTH_012", "Access Token 서명 검증에 실패했습니다"),

    /** Access Token 파싱 실패. */
    TOKEN_PARSE_FAILED(HttpStatus.UNAUTHORIZED, "AUTH_013", "토큰 파싱에 실패했습니다"),

    // --- Guest ---

    /** 게스트 권한으로 접근 불가한 리소스. */
    GUEST_FORBIDDEN(HttpStatus.FORBIDDEN, "AUTH_GUEST_001", "게스트 계정으로는 접근할 수 없습니다"),

    /** 게스트 승격 처리 중 충돌 발생. */
    GUEST_PROMOTE_CONFLICT(HttpStatus.CONFLICT, "AUTH_GUEST_002", "게스트 승격 처리 중 충돌이 발생했습니다"),

    /** 게스트 처리에 필요한 외부 의존성 실패. */
    GUEST_DEPENDENCY_FAILURE(HttpStatus.BAD_GATEWAY, "AUTH_GUEST_003", "게스트 처리 중 외부 서비스 오류가 발생했습니다"),

    // --- Promote ---

    /** 게스트 계정 승격 중 내부 오류 발생. */
    PROMOTE_INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "AUTH_PROMOTE_001", "계정 승격 처리 중 오류가 발생했습니다"),

    /** 이미 소셜 계정이 연결된 사용자의 중복 승격 시도. */
    PROMOTE_ALREADY_LINKED(HttpStatus.CONFLICT, "AUTH_PROMOTE_002", "이미 소셜 계정이 연결된 사용자입니다"),

    // --- CSRF ---

    /** Fetch Metadata 기반 CSRF 검증 실패. */
    CSRF_REJECTED(HttpStatus.FORBIDDEN, "AUTH_CSRF_REJECTED", "요청 출처가 허용되지 않았습니다");

    private final HttpStatus httpStatus;
    private final String code;
    private final String message;

    AuthErrorCode(final HttpStatus httpStatus, final String code, final String message) {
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
     * @return AUTH_NNN 또는 AUTH_GUEST_NNN, AUTH_PROMOTE_NNN 형식의 코드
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
