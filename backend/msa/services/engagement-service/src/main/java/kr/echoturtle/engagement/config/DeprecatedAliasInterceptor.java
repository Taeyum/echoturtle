package kr.echoturtle.engagement.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Deprecated alias 경로에 HTTP Deprecation 헤더를 자동 부착하는 인터셉터.
 *
 * <p>RFC 8594 Sunset + IETF draft Deprecation 헤더를 응답에 추가하여
 * 클라이언트가 신규 경로로 마이그레이션하도록 안내한다.</p>
 *
 * <ul>
 *   <li>{@code Deprecation: true} — 해당 경로가 deprecated 됨을 선언</li>
 *   <li>{@code Sunset: Fri, 15 Aug 2026 00:00:00 GMT} — 2026-08-15 서비스 종료 예정</li>
 *   <li>{@code Link: <new-url>; rel="successor-version"} — 대체 경로 안내</li>
 * </ul>
 *
 * <p>인터셉터 등록은 {@link WebMvcConfig} 에서 수행한다.
 * deprecated alias 경로({@code POST /api/v1/raids/citizen},
 * {@code PATCH /api/v1/raids/citizen/{raidId}}, {@code GET /api/v1/raids/my},
 * {@code POST /api/v1/raids/{raidId}/start}, {@code POST /api/v1/raids/{raidId}/complete},
 * {@code DELETE /api/v1/raids/{raidId}}) 만 적용한다.</p>
 *
 * @since 2026-05-17
 */
@Component
public class DeprecatedAliasInterceptor implements HandlerInterceptor {

    private static final String HEADER_DEPRECATION = "Deprecation";
    private static final String HEADER_SUNSET = "Sunset";
    private static final String HEADER_LINK = "Link";
    private static final String SUNSET_DATE = "Fri, 15 Aug 2026 00:00:00 GMT";

    /**
     * 응답에 Deprecation, Sunset, Link 헤더를 부착한다.
     *
     * <p>{@code preHandle} 시점에 헤더를 부착하여 예외 응답에도 헤더가 포함되도록 한다.</p>
     *
     * @param request  현재 HTTP 요청
     * @param response 현재 HTTP 응답
     * @param handler  매핑된 핸들러 (미사용)
     * @return 항상 {@code true} — 핸들러 실행을 중단하지 않는다
     * @since 2026-05-17
     */
    @Override
    public boolean preHandle(
            @NonNull final HttpServletRequest request,
            @NonNull final HttpServletResponse response,
            @NonNull final Object handler) {
        response.setHeader(HEADER_DEPRECATION, "true");
        response.setHeader(HEADER_SUNSET, SUNSET_DATE);

        final String successorUrl = this.resolveSuccessorUrl(request);
        if (successorUrl != null) {
            response.setHeader(HEADER_LINK, "<" + successorUrl + ">; rel=\"successor-version\"");
        }
        return true;
    }

    private String resolveSuccessorUrl(final HttpServletRequest request) {
        final String path = request.getRequestURI();
        final String method = request.getMethod();

        // POST /api/v1/raids/citizen → POST /api/v1/raids
        if ("POST".equalsIgnoreCase(method) && path.endsWith("/api/v1/raids/citizen")) {
            return "/api/v1/raids";
        }
        // PATCH /api/v1/raids/citizen/{raidId} → PATCH /api/v1/raids/{raidId}
        if ("PATCH".equalsIgnoreCase(method) && path.contains("/api/v1/raids/citizen/")) {
            final String raidId = path.substring(path.lastIndexOf('/') + 1);
            return "/api/v1/raids/" + raidId;
        }
        // GET /api/v1/raids/my → GET /api/v1/raids/me
        if ("GET".equalsIgnoreCase(method) && path.endsWith("/api/v1/raids/my")) {
            return "/api/v1/raids/me";
        }
        // POST /api/v1/raids/{raidId}/start → POST /api/v1/raids/{raidId}/activation
        if ("POST".equalsIgnoreCase(method) && path.endsWith("/start")) {
            return path.substring(0, path.lastIndexOf("/start")) + "/activation";
        }
        // POST /api/v1/raids/{raidId}/complete → POST /api/v1/raids/{raidId}/completion
        if ("POST".equalsIgnoreCase(method) && path.endsWith("/complete")) {
            return path.substring(0, path.lastIndexOf("/complete")) + "/completion";
        }
        // DELETE /api/v1/raids/{raidId} → POST /api/v1/raids/{raidId}/cancellation-requests
        if ("DELETE".equalsIgnoreCase(method) && path.matches(".*/api/v1/raids/[^/]+$")) {
            return path + "/cancellation-requests";
        }
        return null;
    }
}
