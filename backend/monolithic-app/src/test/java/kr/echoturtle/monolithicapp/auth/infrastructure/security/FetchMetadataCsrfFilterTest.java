package kr.echoturtle.monolithicapp.auth.infrastructure.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import kr.echoturtle.monolithicapp.common.api.ProblemDetailFactory;
import kr.echoturtle.monolithicapp.common.security.CsrfOriginAllowlistProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.json.ProblemDetailJacksonMixin;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.time.Clock;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link FetchMetadataCsrfFilter} 단위 테스트.
 *
 * <p>Spring 컨텍스트를 사용하지 않고 {@link MockHttpServletRequest}/{@link MockHttpServletResponse} 와
 * {@link SimpleMeterRegistry} 실제 구현체로 Counter 카운트를 검증한다.</p>
 *
 * @since 2026-04-30
 */
@DisplayName("FetchMetadataCsrfFilter 단위 테스트")
class FetchMetadataCsrfFilterTest {

    private static final String ALLOWED_ORIGIN = "https://echoturtle.kr";
    private static final String CONTENT_TYPE_PROBLEM_JSON = "application/problem+json";

    private SimpleMeterRegistry meterRegistry;
    private FetchMetadataCsrfFilter filter;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        this.meterRegistry = new SimpleMeterRegistry();
        final CsrfOriginAllowlistProperties props =
                new CsrfOriginAllowlistProperties(List.of(ALLOWED_ORIGIN));
        final ProblemDetailFactory problemDetailFactory =
                new ProblemDetailFactory(Clock.systemUTC());
        // ProblemDetailJacksonMixin 등록: setProperty()로 추가된 필드가 flat하게 직렬화되도록 한다.
        this.objectMapper = new ObjectMapper();
        this.objectMapper.addMixIn(ProblemDetail.class, ProblemDetailJacksonMixin.class);
        this.filter = new FetchMetadataCsrfFilter(props, this.meterRegistry, problemDetailFactory, this.objectMapper);
    }

    private double csrfRejectedCount() {
        final var counter = this.meterRegistry.find("auth.csrf_rejected_count").counter();
        return counter == null ? 0.0 : counter.count();
    }

    // =========================================================================
    // Happy Path
    // =========================================================================

    /**
     * 요청이 정상적으로 통과되는 시나리오를 검증한다.
     */
    @Nested
    @DisplayName("HappyPath — 요청 통과")
    class HappyPath {

        @Test
        @DisplayName("Sec-Fetch-Site: same-origin POST /api/v1/auth/token/refresh — chain 통과, counter 0")
        void secFetchSite_sameOrigin_인증쓰기경로_통과() throws Exception {
            // Given
            final MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/auth/token/refresh");
            req.addHeader("Sec-Fetch-Site", "same-origin");
            final MockHttpServletResponse res = new MockHttpServletResponse();
            final MockFilterChain chain = new MockFilterChain();

            // When
            filter.doFilterInternal(req, res, chain);

            // Then
            assertThat(chain.getRequest()).isNotNull(); // chain.doFilter 호출됨
            assertThat(res.getStatus()).isEqualTo(200);
            assertThat(csrfRejectedCount()).isEqualTo(0.0);
        }

        @Test
        @DisplayName("Sec-Fetch-Site: same-site + Origin allowlist + 인증 쓰기 외 경로 — 통과")
        void secFetchSite_sameSite_비인증경로_allowlistOrigin_통과() throws Exception {
            // Given
            final MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/raids");
            req.addHeader("Sec-Fetch-Site", "same-site");
            req.addHeader("Origin", ALLOWED_ORIGIN);
            final MockHttpServletResponse res = new MockHttpServletResponse();
            final MockFilterChain chain = new MockFilterChain();

            // When
            filter.doFilterInternal(req, res, chain);

            // Then
            assertThat(chain.getRequest()).isNotNull();
            assertThat(res.getStatus()).isEqualTo(200);
            assertThat(csrfRejectedCount()).isEqualTo(0.0);
        }

        @Test
        @DisplayName("GET /api/v1/raids (safe method, Sec-Fetch-Site 부재) — 통과")
        void safeMethod_secFetchSite부재_통과() throws Exception {
            // Given
            final MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v1/raids");
            final MockHttpServletResponse res = new MockHttpServletResponse();
            final MockFilterChain chain = new MockFilterChain();

            // When
            filter.doFilterInternal(req, res, chain);

            // Then
            assertThat(chain.getRequest()).isNotNull();
            assertThat(res.getStatus()).isEqualTo(200);
            assertThat(csrfRejectedCount()).isEqualTo(0.0);
        }

        @Test
        @DisplayName("Sec-Fetch-Site: cross-site POST /api/v1/auth/oauth/google/callback — 통과")
        void secFetchSite_crossSite_oauthCallback_통과() throws Exception {
            // Given
            final MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/auth/oauth/google/callback");
            req.addHeader("Sec-Fetch-Site", "cross-site");
            final MockHttpServletResponse res = new MockHttpServletResponse();
            final MockFilterChain chain = new MockFilterChain();

            // When
            filter.doFilterInternal(req, res, chain);

            // Then
            assertThat(chain.getRequest()).isNotNull();
            assertThat(res.getStatus()).isEqualTo(200);
            assertThat(csrfRejectedCount()).isEqualTo(0.0);
        }

        @Test
        @DisplayName("POST /test/auth/token without Origin passes")
        void testAuthToken_originMissing_passes() throws Exception {
            // Given
            final MockHttpServletRequest req = new MockHttpServletRequest("POST", "/test/auth/token");
            final MockHttpServletResponse res = new MockHttpServletResponse();
            final MockFilterChain chain = new MockFilterChain();

            // When
            filter.doFilterInternal(req, res, chain);

            // Then
            assertThat(chain.getRequest()).isNotNull();
            assertThat(res.getStatus()).isEqualTo(200);
            assertThat(csrfRejectedCount()).isEqualTo(0.0);
        }
    }

    // =========================================================================
    // IoT API key 면제
    // =========================================================================

    /**
     * IoT 디바이스(Jetson)의 X-IoT-API-Key 인증 요청이 Fetch Metadata 검증을 면제받는지 검증한다.
     */
    @Nested
    @DisplayName("IoT API key — Fetch Metadata 면제")
    class IotApiKeyExemption {

        @Test
        @DisplayName("POST /api/v1/iot/media + X-IoT-API-Key (Sec-Fetch/Origin 부재, Jetson) — 통과")
        void iotApiKeyRequest_secFetch부재_통과() throws Exception {
            // Given — Jetson Python requests: Sec-Fetch-Site/Origin 없음, X-IoT-API-Key 만
            final MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/iot/media");
            req.addHeader("X-IoT-API-Key", "test-iot-key");
            final MockHttpServletResponse res = new MockHttpServletResponse();
            final MockFilterChain chain = new MockFilterChain();

            // When
            filter.doFilterInternal(req, res, chain);

            // Then
            assertThat(chain.getRequest()).isNotNull();
            assertThat(res.getStatus()).isEqualTo(200);
            assertThat(csrfRejectedCount()).isEqualTo(0.0);
        }

        @Test
        @DisplayName("POST /api/v1/iot/media (X-IoT-API-Key 부재, Sec-Fetch/Origin 부재) — 차단")
        void iotPath_apiKey부재_차단() throws Exception {
            // Given — IoT 경로지만 API key 헤더 없음 → 면제 대상 아님
            final MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/iot/media");
            final MockHttpServletResponse res = new MockHttpServletResponse();
            final MockFilterChain chain = new MockFilterChain();

            // When
            filter.doFilterInternal(req, res, chain);

            // Then
            assertThat(chain.getRequest()).isNull();
            assertThat(res.getStatus()).isEqualTo(403);
            assertThat(csrfRejectedCount()).isEqualTo(1.0);
        }

        @Test
        @DisplayName("POST /api/v1/auth/token/refresh + X-IoT-API-Key (비IoT 경로, 면제 안 함) — 차단")
        void nonIotPath_apiKey있어도_면제안함_차단() throws Exception {
            // Given — X-IoT-API-Key 가 있어도 /api/v1/iot/ 경로가 아니면 면제 대상 아님 (보안 회귀 가드)
            final MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/auth/token/refresh");
            req.addHeader("X-IoT-API-Key", "test-iot-key");
            final MockHttpServletResponse res = new MockHttpServletResponse();
            final MockFilterChain chain = new MockFilterChain();

            // When
            filter.doFilterInternal(req, res, chain);

            // Then
            assertThat(chain.getRequest()).isNull();
            assertThat(res.getStatus()).isEqualTo(403);
            assertThat(csrfRejectedCount()).isEqualTo(1.0);
        }
    }

    // =========================================================================
    // Edge Case
    // =========================================================================

    /**
     * 경계 조건 시나리오를 검증한다.
     */
    @Nested
    @DisplayName("EdgeCase — 경계 조건")
    class EdgeCase {

        @Test
        @DisplayName("Sec-Fetch-Site 부재 + Origin allowlist 일치 POST 일반 경로 — 통과")
        void secFetchSite부재_origin일치_일반경로_통과() throws Exception {
            // Given
            final MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/raids");
            req.addHeader("Origin", ALLOWED_ORIGIN);
            final MockHttpServletResponse res = new MockHttpServletResponse();
            final MockFilterChain chain = new MockFilterChain();

            // When
            filter.doFilterInternal(req, res, chain);

            // Then
            assertThat(chain.getRequest()).isNotNull();
            assertThat(res.getStatus()).isEqualTo(200);
            assertThat(csrfRejectedCount()).isEqualTo(0.0);
        }

        @Test
        @DisplayName("Sec-Fetch-Site 부재 + Origin 부재 POST — 403 + counter 1 + content-type application/problem+json")
        void secFetchSite부재_origin부재_POST_차단() throws Exception {
            // Given
            final MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/raids");
            final MockHttpServletResponse res = new MockHttpServletResponse();
            final MockFilterChain chain = new MockFilterChain();

            // When
            filter.doFilterInternal(req, res, chain);

            // Then
            assertThat(res.getStatus()).isEqualTo(403);
            assertThat(res.getContentType()).startsWith(CONTENT_TYPE_PROBLEM_JSON);
            assertThat(csrfRejectedCount()).isEqualTo(1.0);
            final Map<?, ?> body = objectMapper.readValue(res.getContentAsByteArray(), Map.class);
            assertThat(body.get("code")).isEqualTo("AUTH_CSRF_REJECTED");
        }
    }

    // =========================================================================
    // Negative Case
    // =========================================================================

    /**
     * CSRF 차단이 발생해야 하는 시나리오를 검증한다.
     */
    @Nested
    @DisplayName("NegativeCase — CSRF 차단")
    class NegativeCase {

        @Test
        @DisplayName("Sec-Fetch-Site: cross-site POST — 403 + counter 1")
        void secFetchSite_crossSite_차단() throws Exception {
            // Given
            final MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/raids");
            req.addHeader("Sec-Fetch-Site", "cross-site");
            final MockHttpServletResponse res = new MockHttpServletResponse();
            final MockFilterChain chain = new MockFilterChain();

            // When
            filter.doFilterInternal(req, res, chain);

            // Then
            assertThat(res.getStatus()).isEqualTo(403);
            assertThat(res.getContentType()).startsWith(CONTENT_TYPE_PROBLEM_JSON);
            assertThat(csrfRejectedCount()).isEqualTo(1.0);
        }

        @Test
        @DisplayName("Sec-Fetch-Site: none POST — 403 + counter 1")
        void secFetchSite_none_차단() throws Exception {
            // Given
            final MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/raids");
            req.addHeader("Sec-Fetch-Site", "none");
            final MockHttpServletResponse res = new MockHttpServletResponse();
            final MockFilterChain chain = new MockFilterChain();

            // When
            filter.doFilterInternal(req, res, chain);

            // Then
            assertThat(res.getStatus()).isEqualTo(403);
            assertThat(res.getContentType()).startsWith(CONTENT_TYPE_PROBLEM_JSON);
            assertThat(csrfRejectedCount()).isEqualTo(1.0);
        }

        @Test
        @DisplayName("Sec-Fetch-Site: same-site + 인증 쓰기 경로 + allowlist 외 Origin — 403 + counter 1")
        void secFetchSite_sameSite_인증경로_allowlist외_차단() throws Exception {
            // Given
            final MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/auth/token/refresh");
            req.addHeader("Sec-Fetch-Site", "same-site");
            req.addHeader("Origin", "https://www.echoturtle.kr");
            final MockHttpServletResponse res = new MockHttpServletResponse();
            final MockFilterChain chain = new MockFilterChain();

            // When
            filter.doFilterInternal(req, res, chain);

            // Then
            assertThat(res.getStatus()).isEqualTo(403);
            assertThat(res.getContentType()).startsWith(CONTENT_TYPE_PROBLEM_JSON);
            assertThat(csrfRejectedCount()).isEqualTo(1.0);
        }

        @Test
        @DisplayName("Sec-Fetch-Site: same-site + /api/v1/auth/token/refresh POST + Origin attacker.echoturtle.kr — 403")
        void secFetchSite_sameSite_인증경로_attackerSubdomain_차단() throws Exception {
            // Given
            final MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/auth/token/refresh");
            req.addHeader("Sec-Fetch-Site", "same-site");
            req.addHeader("Origin", "https://attacker.echoturtle.kr");
            final MockHttpServletResponse res = new MockHttpServletResponse();
            final MockFilterChain chain = new MockFilterChain();

            // When
            filter.doFilterInternal(req, res, chain);

            // Then
            assertThat(res.getStatus()).isEqualTo(403);
            assertThat(res.getContentType()).startsWith(CONTENT_TYPE_PROBLEM_JSON);
            assertThat(csrfRejectedCount()).isEqualTo(1.0);
        }

        @Test
        @DisplayName("Sec-Fetch-Site 부재 + Origin attacker.example.com POST — 403")
        void secFetchSite부재_attackerOrigin_차단() throws Exception {
            // Given
            final MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/raids");
            req.addHeader("Origin", "https://attacker.example.com");
            final MockHttpServletResponse res = new MockHttpServletResponse();
            final MockFilterChain chain = new MockFilterChain();

            // When
            filter.doFilterInternal(req, res, chain);

            // Then
            assertThat(res.getStatus()).isEqualTo(403);
            assertThat(res.getContentType()).startsWith(CONTENT_TYPE_PROBLEM_JSON);
            assertThat(csrfRejectedCount()).isEqualTo(1.0);
        }
    }
}
