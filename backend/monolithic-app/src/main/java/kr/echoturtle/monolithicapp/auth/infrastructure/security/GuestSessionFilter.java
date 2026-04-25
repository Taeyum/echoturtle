package kr.echoturtle.monolithicapp.auth.infrastructure.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import kr.echoturtle.monolithicapp.auth.application.GuestSessionService;
import kr.echoturtle.monolithicapp.common.security.GuestAuthentication;
import kr.echoturtle.monolithicapp.common.security.GuestPrincipal;
import kr.echoturtle.monolithicapp.user.application.UserService;
import kr.echoturtle.monolithicapp.user.dto.UserResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Optional;
import java.util.UUID;

/**
 * GUEST_SESSION 쿠키를 해석하여 Redis에서 guestId를 lookup하고 SecurityContext에 {@link GuestPrincipal}을 주입한다.
 *
 * <p>설계 근거: docs/03_security.md §5.1, §9</p>
 *
 * <ul>
 *   <li>JWT가 이미 인증된 경우 SecurityContext를 덮어쓰지 않고 skip한다.</li>
 *   <li>쿠키가 없거나 Redis에 매핑이 없으면(만료) skip한다.</li>
 *   <li>guestId에 해당하는 User가 없으면 skip한다.</li>
 * </ul>
 *
 * <p>이전 위치: {@code common.security.GuestSessionFilter}.
 * ArchUnit commonHasNoDomainDependency 규칙 준수를 위해 {@code auth.infrastructure.security}로 이동.</p>
 *
 * @since 2026-04-25
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class GuestSessionFilter extends OncePerRequestFilter {

    /** GUEST_SESSION 쿠키 이름. */
    public static final String COOKIE_NAME = "GUEST_SESSION";

    private final GuestSessionService guestSessionService;
    private final UserService userService;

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
        if (SecurityContextHolder.getContext().getAuthentication() != null
                && SecurityContextHolder.getContext().getAuthentication().isAuthenticated()) {
            chain.doFilter(request, response);
            return;
        }

        final String cookieValue = readCookie(request, COOKIE_NAME);
        if (cookieValue == null) {
            chain.doFilter(request, response);
            return;
        }

        final Optional<UUID> guestIdOpt = this.guestSessionService.resolveGuestId(cookieValue);
        if (guestIdOpt.isEmpty()) {
            chain.doFilter(request, response);
            return;
        }

        final UUID guestId = guestIdOpt.get();
        final Optional<UserResponse> userOpt = this.userService.findByGuestId(guestId);
        if (userOpt.isEmpty()) {
            log.debug("GUEST_SESSION guestId={}에 해당하는 사용자 없음", guestId);
            chain.doFilter(request, response);
            return;
        }

        final GuestPrincipal principal = new GuestPrincipal(userOpt.get().id(), guestId);
        SecurityContextHolder.getContext().setAuthentication(new GuestAuthentication(principal));
        chain.doFilter(request, response);
    }

    /**
     * 쿠키 배열에서 지정된 이름의 쿠키 값을 추출한다.
     *
     * @param request 서블릿 요청
     * @param name    쿠키 이름
     * @return 쿠키 값 (없으면 null)
     */
    private static String readCookie(final HttpServletRequest request, final String name) {
        final Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (final Cookie cookie : cookies) {
            if (name.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }
}
