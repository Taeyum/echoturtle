package kr.echoturtle.chatmedia.config;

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
 * IoT 디바이스 인증 필터 — {@code X-IoT-API-Key} 헤더 검증.
 *
 * <p>하드웨어 디바이스(젯슨 등) 가 호출하는 {@code /api/v1/iot/media/**} 엔드포인트 전용.
 * 헤더 값이 환경변수 {@code IOT_API_KEY} 와 일치하면 {@link IotDeviceAuthentication} 을
 * SecurityContext 에 세팅한다. JWT 와 무관한 별도 인증 경로.</p>
 *
 * <p>대량 디바이스/세분화된 권한이 필요해지는 시점에는 디바이스별 API key + Spring Authentication
 * 객체 안에 deviceId 보유 패턴으로 확장 가능. 데모/파일럿 단계는 단일 공유 키.</p>
 *
 * <p>이 필터는 {@link IotApiKeySecurityConfig} 의 SecurityFilterChain 안에서만 동작하며,
 * 기존 JWT 체인 ({@code SecurityConfig}) 에는 등록되지 않는다.</p>
 *
 * @since 2026-05
 */
@Slf4j
@RequiredArgsConstructor
public class IotApiKeyAuthFilter extends OncePerRequestFilter {

    /** IoT API key 를 전달하는 요청 헤더 이름. */
    public static final String HEADER_NAME = "X-IoT-API-Key";

    private final String expectedApiKey;

    /**
     * GET/HEAD 은 binary relay (공개 데이터) 라 인증을 건너뛴다.
     *
     * @param request 현재 HTTP 요청
     * @return GET 또는 HEAD 이면 true (필터 스킵)
     */
    @Override
    protected boolean shouldNotFilter(final HttpServletRequest request) {
        return "GET".equalsIgnoreCase(request.getMethod()) || "HEAD".equalsIgnoreCase(request.getMethod());
    }

    /**
     * {@code X-IoT-API-Key} 헤더를 추출하여 환경변수 값과 상수시간 비교한다.
     *
     * <p>헤더가 누락되거나 불일치하면 401 응답을 즉시 전송하고 필터 체인을 중단한다.
     * 검증 통과 시 {@link IotDeviceAuthentication} 을 SecurityContext 에 세팅한다.</p>
     *
     * @param request     현재 HTTP 요청
     * @param response    현재 HTTP 응답
     * @param filterChain 필터 체인
     * @throws ServletException 서블릿 처리 예외
     * @throws IOException      I/O 예외
     */
    @Override
    protected void doFilterInternal(
            final HttpServletRequest request,
            final HttpServletResponse response,
            final FilterChain filterChain
    ) throws ServletException, IOException {
        final String provided = request.getHeader(HEADER_NAME);
        if (provided == null || provided.isBlank()) {
            log.info("iot.media.auth.missing path={} method={}", request.getRequestURI(), request.getMethod());
            response.sendError(HttpServletResponse.SC_UNAUTHORIZED, "missing X-IoT-API-Key header");
            return;
        }
        if (!constantTimeEquals(this.expectedApiKey, provided)) {
            log.info("iot.media.auth.mismatch path={} method={}", request.getRequestURI(), request.getMethod());
            response.sendError(HttpServletResponse.SC_UNAUTHORIZED, "invalid X-IoT-API-Key");
            return;
        }

        SecurityContextHolder.getContext().setAuthentication(IotDeviceAuthentication.authorized());
        filterChain.doFilter(request, response);
    }

    /**
     * 시간 부채널 공격(timing attack) 방어용 상수시간 비교.
     *
     * @param expected 환경변수에서 로드한 기대 값
     * @param provided 요청 헤더로 전달된 값
     * @return 두 값이 동일하면 true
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
     * IoT 디바이스가 API key 검증을 통과했음을 나타내는 Authentication 객체.
     *
     * <p>현재는 익명 디바이스 그룹으로 동작한다. 디바이스별 식별이 필요해지면 principal 을
     * deviceId 로 교체한다.</p>
     */
    public static final class IotDeviceAuthentication extends AbstractAuthenticationToken {

        private static final String PRINCIPAL_NAME = "iot-device";

        private IotDeviceAuthentication() {
            super(List.of(() -> "ROLE_IOT_DEVICE"));
            setAuthenticated(true);
        }

        /**
         * API key 검증 완료 후 사용할 인증 객체를 생성한다.
         *
         * @return 인증된 {@link IotDeviceAuthentication} 인스턴스
         */
        public static IotDeviceAuthentication authorized() {
            return new IotDeviceAuthentication();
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
