package kr.echoturtle.common.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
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
@Order(Ordered.HIGHEST_PRECEDENCE)
public class CorrelationIdFilter extends OncePerRequestFilter {

    /** Correlation ID를 전달하는 HTTP 헤더 이름. */
    public static final String HEADER_NAME = "X-Correlation-Id";

    /** MDC에 Correlation ID를 저장하는 키. */
    public static final String MDC_KEY = "correlationId";

    /** 수신 Correlation ID의 최대 허용 길이 — Outbox correlation_id VARCHAR(64) 와 통일. */
    private static final int MAX_CORRELATION_ID_LENGTH = 64;

    /** 안전한 Correlation ID 문자 패턴 (영문 대소문자·숫자·하이픈·언더스코어). */
    private static final Pattern SAFE_PATTERN = Pattern.compile("[a-zA-Z0-9_-]+");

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
        final String correlationId = resolveOrGenerate(request.getHeader(HEADER_NAME));
        try {
            MDC.put(MDC_KEY, correlationId);
            response.setHeader(HEADER_NAME, correlationId);
            chain.doFilter(request, response);
        } finally {
            MDC.remove(MDC_KEY);
        }
    }

    /**
     * 수신된 Correlation ID 값을 검증하여 안전한 값이면 그대로, 아니면 새 UUID를 반환한다.
     *
     * <p>허용 조건: 비어 있지 않고, 길이가 {@value #MAX_CORRELATION_ID_LENGTH} 이하이며,
     * 영문 대소문자·숫자·하이픈·언더스코어로만 구성된 경우.</p>
     *
     * @param incoming 요청 헤더에서 읽은 Correlation ID 값 (null 허용)
     * @return 검증된 Correlation ID 또는 신규 UUID 문자열
     */
    private String resolveOrGenerate(final String incoming) {
        if (incoming == null || incoming.isBlank()
                || incoming.length() > MAX_CORRELATION_ID_LENGTH
                || !SAFE_PATTERN.matcher(incoming).matches()) {
            return UUID.randomUUID().toString();
        }
        return incoming;
    }
}
