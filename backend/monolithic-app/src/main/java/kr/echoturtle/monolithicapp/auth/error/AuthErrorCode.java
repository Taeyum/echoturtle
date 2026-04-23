package kr.echoturtle.monolithicapp.auth.error;

import kr.echoturtle.monolithicapp.common.error.ErrorCode;
import org.springframework.http.HttpStatus;

/**
 * 인증/인가 도메인 에러 코드 정의.
 *
 * <p>코드 체계: AUTH_001 ~ AUTH_099</p>
 *
 * @since 2026-04-23
 */
public enum AuthErrorCode implements ErrorCode {

    /** 지원하지 않는 OAuth provider. */
    UNSUPPORTED_PROVIDER(HttpStatus.BAD_REQUEST, "AUTH_002", "지원하지 않는 OAuth provider입니다"),

    /** OAuth 토큰 교환 또는 사용자 정보 조회 실패. */
    OAUTH_EXCHANGE_FAILED(HttpStatus.BAD_GATEWAY, "AUTH_003", "OAuth 인증 처리 중 오류가 발생했습니다"),

    /** Refresh Token 형식 오류. */
    REFRESH_TOKEN_FORMAT(HttpStatus.UNAUTHORIZED, "AUTH_006", "Refresh Token 형식이 올바르지 않습니다"),

    /** Refresh Token 만료. */
    REFRESH_TOKEN_EXPIRED(HttpStatus.UNAUTHORIZED, "AUTH_007", "Refresh Token이 만료되었습니다"),

    /** Refresh Token 서명 오류. */
    REFRESH_TOKEN_SIGNATURE(HttpStatus.UNAUTHORIZED, "AUTH_008", "Refresh Token 서명 검증에 실패했습니다"),

    /** Refresh Token 재사용 감지 (family 탈취 의심). */
    REFRESH_TOKEN_REUSE(HttpStatus.UNAUTHORIZED, "AUTH_009", "Refresh Token 재사용이 감지되었습니다"),

    /** Issuer 불일치 또는 Access Token 만료. */
    TOKEN_INVALID(HttpStatus.UNAUTHORIZED, "AUTH_010", "토큰이 유효하지 않습니다"),

    /** Access Token 서명 오류. */
    ACCESS_TOKEN_SIGNATURE(HttpStatus.UNAUTHORIZED, "AUTH_012", "Access Token 서명 검증에 실패했습니다"),

    /** Access Token 파싱 실패. */
    TOKEN_PARSE_FAILED(HttpStatus.UNAUTHORIZED, "AUTH_013", "토큰 파싱에 실패했습니다");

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
     * @return AUTH_NNN 형식의 코드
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
