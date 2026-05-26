package kr.echoturtle.monolithicapp.auth.infrastructure.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import kr.echoturtle.monolithicapp.auth.error.AuthErrorCode;
import kr.echoturtle.monolithicapp.common.api.ProblemDetailFactory;
import kr.echoturtle.monolithicapp.common.security.CsrfOriginAllowlistProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.Set;

/**
 * Fetch Metadata 요청 헤더 기반 CSRF 방어 필터.
 *
 * <p>브라우저가 전송하는 {@code Sec-Fetch-Site} 헤더를 우선 검사하고,
 * 헤더가 없는 레거시 클라이언트에 대해서는 {@code Origin} 헤더를 allowlist와 exact match 한다.
 * 와일드카드 매칭은 절대 허용하지 않는다.</p>
 *
 * <ul>
 *   <li>SAFE method (GET, HEAD, OPTIONS) — 즉시 통과.</li>
 *   <li>{@code Sec-Fetch-Site: same-origin} — 통과.</li>
 *   <li>{@code Sec-Fetch-Site: same-site} — 인증 쓰기 경로에 한해 Origin allowlist 추가 검증.</li>
 *   <li>{@code Sec-Fetch-Site: cross-site} 또는 {@code none} — 즉시 403.</li>
 *   <li>{@code Sec-Fetch-Site} 부재, {@code Origin} allowlist 일치 — 통과.</li>
 *   <li>{@code Sec-Fetch-Site} 부재, {@code Origin} 불일치 또는 부재 — 403.</li>
 * </ul>
 *
 * <p>차단 시 {@code auth.csrf_rejected_count} Micrometer Counter를 증가시키고
 * RFC 9457 ProblemDetail 형식으로 응답을 내보낸다.</p>
 *
 * @since 2026-04-30
 */
@Slf4j
@Component
public class FetchMetadataCsrfFilter extends OncePerRequestFilter {

    private static final String HEADER_SEC_FETCH_SITE = "Sec-Fetch-Site";
    private static final String HEADER_ORIGIN = "Origin";
    private static final String VALUE_SAME_ORIGIN = "same-origin";
    private static final String VALUE_SAME_SITE = "same-site";
    private static final String OAUTH_CALLBACK_PATH_PREFIX = "/api/v1/auth/oauth/";
    private static final String OAUTH_CALLBACK_PATH_SUFFIX = "/callback";
    private static final String TEST_AUTH_TOKEN_PATH = "/test/auth/token";
    private static final String IOT_PATH_PREFIX = "/api/v1/iot/";
    private static final String IOT_API_KEY_HEADER = "X-IoT-API-Key";

    private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS");

    /**
     * Origin allowlist 검증이 적용되는 인증 쓰기 경로.
     *
     * <p>same-site 요청이라 하더라도 이 경로들은 추가 Origin 검증이 필요하다.</p>
     */
    private static final Set<String> AUTH_WRITE_PATHS = Set.of(
            "/api/v1/auth/token/refresh"
    );

    private final List<String> allowedOrigins;
    private final Counter csrfRejectedCounter;
    private final ProblemDetailFactory problemDetailFactory;
    private final ObjectMapper objectMapper;

    /**
     * 의존성을 주입하고 Micrometer Counter를 등록한다.
     *
     * @param props                CSRF allowlist 설정
     * @param meterRegistry        Micrometer 레지스트리
     * @param problemDetailFactory RFC 9457 응답 본문 팩토리
     * @param objectMapper         JSON 직렬화기
     */
    public FetchMetadataCsrfFilter(final CsrfOriginAllowlistProperties props,
                                   final MeterRegistry meterRegistry,
                                   final ProblemDetailFactory problemDetailFactory,
                                   final ObjectMapper objectMapper) {
        this.allowedOrigins = List.copyOf(props.allowedOrigins());
        this.csrfRejectedCounter = Counter.builder("auth.csrf_rejected_count")
                .description("Fetch Metadata 기반 CSRF 차단 횟수")
                .register(meterRegistry);
        this.problemDetailFactory = problemDetailFactory;
        this.objectMapper = objectMapper;
    }

    /**
     * 요청 단위 1회 처리. Fetch Metadata 헤더를 검사하여 CSRF 공격 가능성이 있는 요청을 403으로 차단한다.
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
        if (isOAuthCallback(request) || isTestAuthToken(request) || isIotApiKeyRequest(request)) {
            chain.doFilter(request, response);
            return;
        }

        // 1. SAFE method — 통과
        if (SAFE_METHODS.contains(request.getMethod())) {
            chain.doFilter(request, response);
            return;
        }

        final String secFetchSite = request.getHeader(HEADER_SEC_FETCH_SITE);

        // 2. Sec-Fetch-Site 헤더 우선 판정
        if (secFetchSite != null) {
            if (VALUE_SAME_ORIGIN.equals(secFetchSite)) {
                chain.doFilter(request, response);
                return;
            }

            if (VALUE_SAME_SITE.equals(secFetchSite)) {
                // 인증 쓰기 경로는 Origin allowlist 추가 검증
                if (AUTH_WRITE_PATHS.contains(request.getRequestURI())) {
                    final String origin = request.getHeader(HEADER_ORIGIN);
                    if (!this.allowedOrigins.contains(origin)) {
                        this.rejectRequest(request, response,
                                "same-site 인증 쓰기 경로: Origin 불일치 — " + origin);
                        return;
                    }
                }
                chain.doFilter(request, response);
                return;
            }

            // cross-site 또는 none — 즉시 차단
            this.rejectRequest(request, response,
                    "Sec-Fetch-Site 차단: " + secFetchSite);
            return;
        }

        // 3. Sec-Fetch-Site 부재 — Origin 헤더 exact allowlist 검증
        final String origin = request.getHeader(HEADER_ORIGIN);
        if (origin != null && this.allowedOrigins.contains(origin)) {
            chain.doFilter(request, response);
            return;
        }

        this.rejectRequest(request, response,
                "Sec-Fetch-Site 부재, Origin 불일치 또는 부재 — " + origin);
    }

    private static boolean isOAuthCallback(final HttpServletRequest request) {
        final String uri = request.getRequestURI();
        return "POST".equals(request.getMethod())
                && uri.startsWith(OAUTH_CALLBACK_PATH_PREFIX)
                && uri.endsWith(OAUTH_CALLBACK_PATH_SUFFIX);
    }

    private static boolean isTestAuthToken(final HttpServletRequest request) {
        return "POST".equals(request.getMethod())
                && TEST_AUTH_TOKEN_PATH.equals(request.getRequestURI());
    }

    /**
     * IoT 디바이스(Jetson)의 X-IoT-API-Key 인증 요청인지 판정한다.
     *
     * <p>IoT 디바이스는 브라우저가 아니라 {@code Sec-Fetch-Site} / {@code Origin} 헤더를 전송하지 않으므로
     * Fetch Metadata 검증을 통과할 수 없다. 그러나 {@code X-IoT-API-Key} 는 custom 헤더라 브라우저가
     * cross-site 로 자동 전송할 수 없고(CORS preflight 차단), 공격자는 키 값을 알 수 없으므로 CSRF 공격이
     * 불가능하다. 따라서 {@code /api/v1/iot/} 경로 + API key 헤더를 가진 요청은 CSRF 검증을 면제한다.
     * 실제 키 검증은 후속 {@code IotApiKeyAuthFilter} 가 수행하므로 인증 우회는 발생하지 않는다.</p>
     *
     * @param request 서블릿 요청
     * @return IoT API key 인증 경로의 요청이면 {@code true}
     */
    private static boolean isIotApiKeyRequest(final HttpServletRequest request) {
        return request.getRequestURI().startsWith(IOT_PATH_PREFIX)
                && request.getHeader(IOT_API_KEY_HEADER) != null;
    }

    /**
     * CSRF 차단 응답을 기록하고 403 ProblemDetail 본문을 전송한다.
     *
     * @param request  서블릿 요청
     * @param response 서블릿 응답
     * @param reason   차단 사유 (로그용)
     * @throws IOException I/O 예외
     */
    private void rejectRequest(final HttpServletRequest request,
                                final HttpServletResponse response,
                                final String reason) throws IOException {
        log.warn("[FetchMetadataCsrfFilter] CSRF 차단: method={}, uri={}, reason={}",
                request.getMethod(), request.getRequestURI(), reason);
        this.csrfRejectedCounter.increment();

        final ProblemDetail pd = this.problemDetailFactory.of(
                AuthErrorCode.CSRF_REJECTED,
                AuthErrorCode.CSRF_REJECTED.message(),
                request
        );

        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setContentType("application/problem+json");
        response.getOutputStream().write(this.objectMapper.writeValueAsBytes(pd));
    }
}
