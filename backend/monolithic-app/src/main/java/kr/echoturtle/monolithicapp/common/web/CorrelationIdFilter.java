package kr.echoturtle.monolithicapp.common.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 요청마다 Correlation ID를 생성하거나 전파하여 MDC에 저장하는 필터.
 *
 * <p>{@value #HEADER_NAME} 요청 헤더가 있으면 해당 값을 사용하고, 없으면 UUID를 생성한다.
 * 생성된 Correlation ID는 MDC {@value #MDC_KEY}에 저장되고 응답 헤더에도 echo back되어
 * 클라이언트가 요청을 추적할 수 있다. 요청 처리가 완료되면 MDC에서 반드시 제거한다.</p>
 *
 * @since 2026-04-26
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class CorrelationIdFilter extends OncePerRequestFilter {

    /** Correlation ID를 전달하는 HTTP 헤더 이름. */
    public static final String HEADER_NAME = "X-Correlation-Id";

    /** MDC에 Correlation ID를 저장하는 키. */
    public static final String MDC_KEY = "correlationId";

    /**
     * 요청에서 Correlation ID를 추출하거나 신규 생성하여 MDC에 설정하고 응답 헤더에 echo back한다.
     *
     * @param request  현재 HTTP 요청
     * @param response 현재 HTTP 응답
     * @param chain    다음 필터 체인
     * @throws ServletException 서블릿 예외
     * @throws IOException      I/O 예외
     */
    @Override
    protected void doFilterInternal(final HttpServletRequest request,
                                    final HttpServletResponse response,
                                    final FilterChain chain) throws ServletException, IOException {
        final String incoming = request.getHeader(HEADER_NAME);
        final String correlationId = (incoming != null && !incoming.isBlank())
                ? incoming : UUID.randomUUID().toString();
        try {
            MDC.put(MDC_KEY, correlationId);
            response.setHeader(HEADER_NAME, correlationId);
            chain.doFilter(request, response);
        } finally {
            MDC.remove(MDC_KEY);
        }
    }
}
