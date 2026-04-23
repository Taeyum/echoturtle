package kr.echoturtle.monolithicapp.common.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Authorization 헤더의 Bearer JWT 를 해석하여 SecurityContext 에 UserPrincipal 을 주입한다.
 *
 * <p>설계 근거: docs/03_security.md §5.1</p>
 *
 * <ul>
 *   <li>Authorization 헤더가 없으면 통과 (다음 필터에서 GUEST 또는 anonymous로 처리).</li>
 *   <li>JWT 검증은 JwtTokenValidator(별도 빈)가 담당. 본 클래스는 추출/위임만.</li>
 *   <li>검증 실패 시 401 응답 → CommonAuthenticationEntryPoint 가 RFC 9457 ProblemDetail 변환.</li>
 * </ul>
 *
 * @since 2026-04-22
 */
@Slf4j
@Component
public class JwtAuthFilter extends OncePerRequestFilter {

    private static final String HEADER_AUTHORIZATION = "Authorization";
    private static final String BEARER_PREFIX = "Bearer ";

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
        final String header = request.getHeader(HEADER_AUTHORIZATION);
        if (header != null && header.startsWith(BEARER_PREFIX)) {
            final String token = header.substring(BEARER_PREFIX.length());
            try {
                // TODO: JwtTokenValidator 빈 주입 후 검증 → SecurityContextHolder 에 UserPrincipal 주입
                // UserPrincipal principal = jwtTokenValidator.validateAccess(token);
                // SecurityContext context = SecurityContextHolder.createEmptyContext();
                // context.setAuthentication(principal.toAuthentication());
                // SecurityContextHolder.setContext(context);
                log.debug("JWT 토큰 처리 placeholder (token len={})", token.length());
            } catch (final RuntimeException ex) {
                log.warn("JWT 검증 실패: {}", ex.getMessage());
                SecurityContextHolder.clearContext();
            }
        }
        chain.doFilter(request, response);
    }
}
