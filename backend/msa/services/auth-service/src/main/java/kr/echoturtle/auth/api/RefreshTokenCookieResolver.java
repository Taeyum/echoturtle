package kr.echoturtle.auth.api;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

/**
 * Refresh Token 을 Cookie 에서 추출하는 단일 책임 컴포넌트.
 *
 * <p>Cookie 에 {@code REFRESH_TOKEN} 이 존재하면 토큰 값을 반환한다.
 * Cookie 가 없으면 null 을 반환한다.</p>
 *
 * @since 2026-05-10
 */
@Component
public class RefreshTokenCookieResolver {

    /** Refresh Token 쿠키 이름. */
    public static final String REFRESH_COOKIE_NAME = "REFRESH_TOKEN";

    /**
     * 요청 Cookie 에서 Refresh Token 을 추출한다.
     *
     * @param req 현재 HTTP 요청
     * @return 추출된 Refresh Token 문자열, Cookie 부재 시 null
     */
    public String resolve(final HttpServletRequest req) {
        final Cookie[] cookies = req.getCookies();
        if (cookies == null) {
            return null;
        }
        for (final Cookie cookie : cookies) {
            if (REFRESH_COOKIE_NAME.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }
}
