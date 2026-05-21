package kr.echoturtle.common.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;

/**
 * 외부 진입 요청에서 신뢰 헤더 4종을 제거하는 필터.
 *
 * <p>게이트웨이 없이 애플리케이션이 외부에 직접 노출되는 단계에서,
 * 악의적 클라이언트가 {@link TrustedHeaders} 헤더를 위조 주입하여
 * 인증을 우회하는 것을 방지한다.</p>
 *
 * <p>{@link HttpServletRequestWrapper}로 요청을 래핑하여
 * 헤더 조회 메서드를 오버라이드한다. case-insensitive 비교를 적용한다.</p>
 *
 * <p>빈 등록은 {@link CommonSecurityAutoConfiguration}이 담당한다.
 * {@code echoturtle.security.trusted-header-stripping.enabled=true} 설정 시에만 활성화된다.</p>
 *
 * @since 2026-04-29
 */
@Order(Ordered.HIGHEST_PRECEDENCE)
public class TrustedHeaderStrippingFilter extends OncePerRequestFilter {

    /**
     * 요청을 {@link StrippedRequest}로 래핑하여 신뢰 헤더를 마스킹한 뒤 다음 필터로 전달한다.
     *
     * @param request  원본 서블릿 요청
     * @param response 서블릿 응답
     * @param chain    필터 체인
     * @throws ServletException 서블릿 예외
     * @throws IOException      I/O 예외
     */
    @Override
    protected void doFilterInternal(final HttpServletRequest request,
                                    final HttpServletResponse response,
                                    final FilterChain chain) throws ServletException, IOException {
        chain.doFilter(new StrippedRequest(request), response);
    }

    /**
     * 신뢰 헤더 4종을 마스킹하는 요청 래퍼.
     *
     * <p>헤더 이름 비교는 모두 case-insensitive로 수행한다.</p>
     */
    private static final class StrippedRequest extends HttpServletRequestWrapper {

        /**
         * 원본 요청을 래핑한다.
         *
         * @param request 원본 서블릿 요청
         */
        StrippedRequest(final HttpServletRequest request) {
            super(request);
        }

        /**
         * 신뢰 헤더 이름이면 {@code null}을 반환하고, 그 외는 원본 값을 반환한다.
         *
         * @param name 헤더 이름
         * @return 헤더 값 (신뢰 헤더면 {@code null})
         */
        @Override
        public String getHeader(final String name) {
            if (TrustedHeaders.containsIgnoreCase(name)) {
                return null;
            }
            return super.getHeader(name);
        }

        /**
         * 신뢰 헤더 이름이면 빈 {@link Enumeration}을 반환하고, 그 외는 원본 값을 반환한다.
         *
         * @param name 헤더 이름
         * @return 헤더 값 열거 (신뢰 헤더면 빈 enumeration)
         */
        @Override
        public Enumeration<String> getHeaders(final String name) {
            if (TrustedHeaders.containsIgnoreCase(name)) {
                return Collections.emptyEnumeration();
            }
            return super.getHeaders(name);
        }

        /**
         * 신뢰 헤더 4종을 제외한 헤더 이름 열거를 반환한다.
         *
         * @return 신뢰 헤더를 제외한 헤더 이름 enumeration
         */
        @Override
        public Enumeration<String> getHeaderNames() {
            final Enumeration<String> original = super.getHeaderNames();
            if (original == null) {
                return Collections.emptyEnumeration();
            }
            final List<String> filtered = Collections.list(original).stream()
                    .filter(name -> !TrustedHeaders.containsIgnoreCase(name))
                    .toList();
            return Collections.enumeration(filtered);
        }
    }
}
