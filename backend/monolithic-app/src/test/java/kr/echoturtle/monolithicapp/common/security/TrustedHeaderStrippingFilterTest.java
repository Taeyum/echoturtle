package kr.echoturtle.monolithicapp.common.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/**
 * {@link TrustedHeaderStrippingFilter} 단위 테스트.
 *
 * <p>서블릿 컨테이너 없이 plain JUnit 5 + {@link org.springframework.mock.web.MockHttpServletRequest}를 사용한다.</p>
 *
 * @since 2026-04-29
 */
@DisplayName("TrustedHeaderStrippingFilter")
class TrustedHeaderStrippingFilterTest {

    private TrustedHeaderStrippingFilter filter;
    private MockHttpServletResponse response;
    private FilterChain chain;

    @BeforeEach
    void setUp() {
        this.filter = new TrustedHeaderStrippingFilter();
        this.response = new MockHttpServletResponse();
        this.chain = mock(FilterChain.class);
    }

    @Nested
    @DisplayName("Happy Path — 정상 통과")
    class HappyPath {

        @Test
        @DisplayName("신뢰 헤더가 없는 요청은 다른 헤더를 보존하며 통과된다")
        void doFilterInternal_normalRequest_passesThrough() throws Exception {
            final MockHttpServletRequest request = new MockHttpServletRequest();
            request.addHeader("Authorization", "Bearer token");
            request.addHeader("Content-Type", "application/json");

            filter.doFilterInternal(request, response, chain);

            verify(chain).doFilter(any(HttpServletRequest.class), eq(response));
        }

        @Test
        @DisplayName("Authorization, Cookie 등 다른 헤더는 래핑 후에도 보존된다")
        void doFilterInternal_otherHeadersPreserved() throws Exception {
            final MockHttpServletRequest request = new MockHttpServletRequest();
            request.addHeader("Authorization", "Bearer token");
            request.addHeader("Cookie", "SESSION=abc");
            request.addHeader(TrustedHeaders.X_USER_ID, "should-be-stripped");

            final HttpServletRequest[] capturedRequest = new HttpServletRequest[1];
            final FilterChain capturingChain = (req, res) -> capturedRequest[0] = (HttpServletRequest) req;

            filter.doFilterInternal(request, response, capturingChain);

            assertThat(capturedRequest[0].getHeader("Authorization")).isEqualTo("Bearer token");
            assertThat(capturedRequest[0].getHeader("Cookie")).isEqualTo("SESSION=abc");
        }
    }

    @Nested
    @DisplayName("Negative Test — 신뢰 헤더 제거")
    class NegativeTest {

        @Test
        @DisplayName("X-User-Id 헤더가 래핑된 요청에서 null을 반환한다")
        void doFilterInternal_strippsXUserId() throws Exception {
            final MockHttpServletRequest request = new MockHttpServletRequest();
            request.addHeader(TrustedHeaders.X_USER_ID, "user-123");

            final HttpServletRequest[] capturedRequest = new HttpServletRequest[1];
            final FilterChain capturingChain = (req, res) -> capturedRequest[0] = (HttpServletRequest) req;

            filter.doFilterInternal(request, response, capturingChain);

            assertThat(capturedRequest[0].getHeader(TrustedHeaders.X_USER_ID)).isNull();
            assertThat(Collections.list(capturedRequest[0].getHeaders(TrustedHeaders.X_USER_ID))).isEmpty();
        }

        @Test
        @DisplayName("신뢰 헤더 4종 모두 래핑된 요청에서 null을 반환한다")
        void doFilterInternal_strippsAllFourHeaders() throws Exception {
            final MockHttpServletRequest request = new MockHttpServletRequest();
            request.addHeader(TrustedHeaders.X_USER_ID, "user-123");
            request.addHeader(TrustedHeaders.X_USER_ROLE, "USER");
            request.addHeader(TrustedHeaders.X_ACCOUNT_STATE, "ACTIVE");
            request.addHeader(TrustedHeaders.X_GUEST_ID, "guest-456");

            final HttpServletRequest[] capturedRequest = new HttpServletRequest[1];
            final FilterChain capturingChain = (req, res) -> capturedRequest[0] = (HttpServletRequest) req;

            filter.doFilterInternal(request, response, capturingChain);

            assertThat(capturedRequest[0].getHeader(TrustedHeaders.X_USER_ID)).isNull();
            assertThat(capturedRequest[0].getHeader(TrustedHeaders.X_USER_ROLE)).isNull();
            assertThat(capturedRequest[0].getHeader(TrustedHeaders.X_ACCOUNT_STATE)).isNull();
            assertThat(capturedRequest[0].getHeader(TrustedHeaders.X_GUEST_ID)).isNull();

            final List<String> headerNames = Collections.list(capturedRequest[0].getHeaderNames());
            assertThat(headerNames).doesNotContainAnyElementsOf(
                    List.of(TrustedHeaders.X_USER_ID, TrustedHeaders.X_USER_ROLE,
                            TrustedHeaders.X_ACCOUNT_STATE, TrustedHeaders.X_GUEST_ID));
        }

        @Test
        @DisplayName("소문자 신뢰 헤더(x-user-id)도 stripping 된다 — HTTP 헤더 case-insensitive 준수")
        void doFilterInternal_caseInsensitive() throws Exception {
            final MockHttpServletRequest request = new MockHttpServletRequest();
            request.addHeader("x-user-id", "user-999");
            request.addHeader("x-user-role", "ADMIN");

            final HttpServletRequest[] capturedRequest = new HttpServletRequest[1];
            final FilterChain capturingChain = (req, res) -> capturedRequest[0] = (HttpServletRequest) req;

            filter.doFilterInternal(request, response, capturingChain);

            assertThat(capturedRequest[0].getHeader("x-user-id")).isNull();
            assertThat(capturedRequest[0].getHeader("X-User-Id")).isNull();
            assertThat(capturedRequest[0].getHeader("x-user-role")).isNull();
            assertThat(capturedRequest[0].getHeader("X-User-Role")).isNull();
        }
    }
}
