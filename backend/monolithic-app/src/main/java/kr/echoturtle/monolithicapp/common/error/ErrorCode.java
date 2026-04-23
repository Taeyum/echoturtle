package kr.echoturtle.monolithicapp.common.error;

import org.springframework.http.HttpStatus;

/**
 * 모든 도메인 ErrorCode enum이 구현하는 공통 인터페이스.
 *
 * <p>예시</p>
 * <pre>
 * enum AuthErrorCode implements ErrorCode {
 *     INVALID_TOKEN(HttpStatus.UNAUTHORIZED, "AUTH_001", "잘못된 토큰입니다");
 *     // ...
 * }
 * </pre>
 *
 * <p>도메인 코드 prefix: <code>AUTH_/USER_/ENG_/CHAT_/RDE_/RCL_/COMMON_</code></p>
 *
 * @since 2026-04-23
 */
public interface ErrorCode {

    /**
     * HTTP 상태 코드를 반환한다 (4xx/5xx).
     *
     * @return HTTP 상태
     */
    HttpStatus status();

    /**
     * 도메인 prefix + 3자리 번호 형식의 코드를 반환한다 (예: AUTH_001).
     *
     * @return 도메인 코드 문자열
     */
    String code();

    /**
     * 사용자에게 노출 가능한 한글 메시지를 반환한다.
     *
     * @return 한글 메시지
     */
    String message();
}
