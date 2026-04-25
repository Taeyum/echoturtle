package kr.echoturtle.monolithicapp.auth.infrastructure.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import kr.echoturtle.monolithicapp.auth.infrastructure.jwt.JwtClaims;
import kr.echoturtle.monolithicapp.auth.infrastructure.jwt.JwtTokenValidator;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.common.security.UserAuthentication;
import kr.echoturtle.monolithicapp.common.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Authorization 헤더의 Bearer JWT를 검증하여 SecurityContext에 {@link UserPrincipal}을 주입한다.
 *
 * <p>설계 근거: docs/03_security.md §5.1</p>
 *
 * <ul>
 *   <li>Authorization 헤더가 없으면 통과 (다음 필터에서 GUEST 또는 anonymous로 처리).</li>
 *   <li>JWT 검증은 {@link JwtTokenValidator}가 담당. 본 클래스는 추출/위임만 수행한다.</li>
 *   <li>검증 실패 시 SecurityContext에 주입하지 않고 통과 → 보호 endpoint 진입 시
 *       {@code CommonAuthenticationEntryPoint}가 401 응답을 처리한다.</li>
 * </ul>
 *
 * <p>이전 위치: {@code common.security.JwtAuthFilter}.
 * ArchUnit commonHasNoDomainDependency 규칙 준수를 위해 {@code auth.infrastructure.security}로 이동.</p>
 *
 * @since 2026-04-25
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class JwtAuthFilter extends OncePerRequestFilter {

    private static final String HEADER_AUTHORIZATION = "Authorization";
    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtTokenValidator validator;

    /**
     * 요청 단위 1회 처리. Bearer 토큰을 추출하여 검증 후 SecurityContext에 주입한다.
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
        if (header == null || !header.startsWith(BEARER_PREFIX)) {
            chain.doFilter(request, response);
            return;
        }
        final String token = header.substring(BEARER_PREFIX.length()).trim();
        try {
            final JwtClaims claims = this.validator.validateAccess(token);
            final UserPrincipal principal = new UserPrincipal(
                    claims.sub(), claims.role(), claims.accountState(), claims.guestId());
            SecurityContextHolder.getContext().setAuthentication(new UserAuthentication(principal));
        } catch (final BusinessException e) {
            // SecurityContext에 주입하지 않고 통과 → CommonAuthenticationEntryPoint가 401 처리
            log.debug("[JwtAuthFilter] 토큰 검증 실패: code={}, message={}", e.getErrorCode().code(), e.getMessage());
        }
        chain.doFilter(request, response);
    }
}
