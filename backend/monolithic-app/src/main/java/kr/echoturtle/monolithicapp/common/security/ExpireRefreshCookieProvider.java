package kr.echoturtle.monolithicapp.common.security;

import org.springframework.http.ResponseCookie;

/**
 * Refresh Token 만료 쿠키를 제공하는 포트 인터페이스.
 *
 * <p>{@code common.api.GlobalExceptionHandler}가 재사용 감지 시 Refresh Token 쿠키를 만료시켜야 하지만,
 * {@code common} 계층은 {@code auth} 계층에 직접 의존할 수 없다.
 * 이 인터페이스를 통해 의존성을 역전하여 계층 간 순환 의존을 방지한다.</p>
 *
 * <p>구현체: {@code auth.infrastructure.security.AuthCookieFactory}</p>
 *
 * @since 2026-04-29
 */
public interface ExpireRefreshCookieProvider {

    /**
     * Refresh Token 쿠키를 즉시 만료시키는 {@link ResponseCookie}를 생성한다.
     *
     * @return Max-Age=0 이 설정된 Refresh Token 만료 쿠키
     */
    ResponseCookie buildExpireRefreshCookie();
}
