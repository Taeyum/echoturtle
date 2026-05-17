package kr.echoturtle.monolithicapp.iot.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * 운영자/관리자 인증 필터 — {@code X-Admin-API-Key} 헤더 검증.
 *
 * <p>{@code /api/v1/iot/robots/**} 경로 (로봇 명령 발신 endpoint) 전용.
 * 헤더 값이 환경변수 {@code ADMIN_API_KEY} 와 일치하면 {@link AdminAuthentication} 을
 * SecurityContext 에 세팅한다. JWT 와 무관한 별도 인증 경로 — 데모/운영자가 curl/Postman 으로
 * 명령을 발신할 수 있도록 단순화.</p>
 *
 * <p>{@link IotApiKeyAuthFilter} 와 동일 패턴 (다른 헤더명/principal). 향후 디바이스별 API key
 * 또는 raid host 권한 도입 시 확장.</p>
 *
 * <p>이 필터는 {@link AdminApiKeySecurityConfig} 의 SecurityFilterChain 안에서만 동작하며,
 * 기존 JWT/IoT 디바이스 체인에는 등록되지 않는다.</p>
 *
 * @since 2026-05
 */
@Slf4j
@RequiredArgsConstructor
public class AdminApiKeyAuthFilter extends OncePerRequestFilter {

    public static final String HEADER_NAME = "X-Admin-API-Key";

    private final String expectedApiKey;

    @Override
    protected void doFilterInternal(
            final HttpServletRequest request,
            final HttpServletResponse response,
            final FilterChain filterChain
    ) throws ServletException, IOException {
        final String provided = request.getHeader(HEADER_NAME);
        if (provided == null || provided.isBlank()) {
            log.info("iot.admin.auth.missing path={} method={}", request.getRequestURI(), request.getMethod());
            response.sendError(HttpServletResponse.SC_UNAUTHORIZED, "missing X-Admin-API-Key header");
            return;
        }
        if (!constantTimeEquals(this.expectedApiKey, provided)) {
            log.info("iot.admin.auth.mismatch path={} method={}", request.getRequestURI(), request.getMethod());
            response.sendError(HttpServletResponse.SC_UNAUTHORIZED, "invalid X-Admin-API-Key");
            return;
        }

        SecurityContextHolder.getContext().setAuthentication(AdminAuthentication.authorized());
        filterChain.doFilter(request, response);
    }

    /**
     * 시간 부채널 공격(timing attack) 방어용 상수시간 비교.
     */
    private static boolean constantTimeEquals(final String expected, final String provided) {
        if (expected == null || provided == null) {
            return false;
        }
        final byte[] a = expected.getBytes();
        final byte[] b = provided.getBytes();
        if (a.length != b.length) {
            return false;
        }
        int diff = 0;
        for (int i = 0; i < a.length; i++) {
            diff |= a[i] ^ b[i];
        }
        return diff == 0;
    }

    /**
     * 운영자가 X-Admin-API-Key 검증을 통과했음을 나타내는 Authentication 객체.
     *
     * <p>현재는 단일 공유 키 — 모든 통과 요청이 동일 principal. 향후 운영자 식별 필요 시
     * principal 을 사용자명 으로 교체.</p>
     */
    public static final class AdminAuthentication extends AbstractAuthenticationToken {

        private static final String PRINCIPAL_NAME = "iot-admin";

        private AdminAuthentication() {
            super(List.of(() -> "ROLE_IOT_ADMIN"));
            setAuthenticated(true);
        }

        public static AdminAuthentication authorized() {
            return new AdminAuthentication();
        }

        @Override
        public Object getCredentials() {
            return "N/A";
        }

        @Override
        public Object getPrincipal() {
            return PRINCIPAL_NAME;
        }
    }
}
