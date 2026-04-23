package kr.echoturtle.monolithicapp.common.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Arrays;
import java.util.Optional;

/**
 * GUEST_SESSION 쿠키를 해석하여 Redis 에서 guest_id 를 lookup, SecurityContext 에 GuestPrincipal 을 주입한다.
 *
 * <p>설계 근거: docs/03_security.md §5.1, §9</p>
 *
 * <ul>
 *   <li>쿠키가 없으면 통과 (다음 필터에서 JWT 또는 anonymous 처리).</li>
 *   <li>Redis lookup 실패(키 만료) 시 SecurityContext 에 주입하지 않고 통과.</li>
 *   <li>JWT 인증과 GUEST_SESSION 이 동시에 존재할 경우, JWT 가 우선 (JwtAuthFilter 가 이후 실행).</li>
 * </ul>
 *
 * @since 2026-04-22
 */
@Slf4j
@Component
public class GuestSessionFilter extends OncePerRequestFilter {

    private static final String GUEST_COOKIE_NAME = "GUEST_SESSION";

    /**
     * 요청 단위 1회 처리.
     *
     * @param request  서블릿 요청
     * @param response 서블릿 응답
     * @param chain    필터 체인
     * @throws ServletException 서블릿 예외
     * @throws IOException      I/O 예외
     */
    @Override
    protected void doFilterInternal(final HttpServletRequest request,
                                    final HttpServletResponse response,
                                    final FilterChain chain) throws ServletException, IOException {
        final Optional<String> guestSessionKey = this.extractGuestCookie(request);
        if (guestSessionKey.isPresent()) {
            try {
                // TODO: GuestSessionLookup.lookup(guestSessionKey.get()) → guestId 조회
                // GuestPrincipal principal = new GuestPrincipal(guestId);
                // SecurityContextHolder.setContext(...);
                log.debug("GUEST_SESSION cookie 처리 placeholder (key len={})", guestSessionKey.get().length());
            } catch (final RuntimeException ex) {
                log.warn("GUEST_SESSION lookup 실패: {}", ex.getMessage());
            }
        }
        chain.doFilter(request, response);
    }

    /**
     * 쿠키에서 GUEST_SESSION 값을 추출한다.
     *
     * @param request 서블릿 요청
     * @return 쿠키 값 (없으면 Optional.empty())
     */
    private Optional<String> extractGuestCookie(final HttpServletRequest request) {
        final Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return Optional.empty();
        }
        return Arrays.stream(cookies)
                .filter(c -> GUEST_COOKIE_NAME.equals(c.getName()))
                .map(Cookie::getValue)
                .filter(v -> v != null && !v.isBlank())
                .findFirst();
    }
}
