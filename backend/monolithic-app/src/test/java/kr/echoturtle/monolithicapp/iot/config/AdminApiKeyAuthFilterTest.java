package kr.echoturtle.monolithicapp.iot.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@DisplayName("AdminApiKeyAuthFilter")
class AdminApiKeyAuthFilterTest {

    private static final String EXPECTED_KEY = "admin-test-key-1234567890abcdef";

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("헤더 누락 시 401 + chain 미진행")
    void missingHeader_returns401() throws Exception {
        final AdminApiKeyAuthFilter sut = new AdminApiKeyAuthFilter(EXPECTED_KEY);
        final MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/iot/robots/turtle_small_001/commands");
        final MockHttpServletResponse res = new MockHttpServletResponse();
        final FilterChain chain = mock(FilterChain.class);

        sut.doFilter(req, res, chain);

        assertThat(res.getStatus()).isEqualTo(HttpServletResponse.SC_UNAUTHORIZED);
        verify(chain, never()).doFilter(req, res);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    @DisplayName("헤더 값 불일치 시 401")
    void wrongKey_returns401() throws Exception {
        final AdminApiKeyAuthFilter sut = new AdminApiKeyAuthFilter(EXPECTED_KEY);
        final MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/iot/robots/turtle_small_001/commands");
        req.addHeader(AdminApiKeyAuthFilter.HEADER_NAME, "WRONG_KEY_XXX");
        final MockHttpServletResponse res = new MockHttpServletResponse();
        final FilterChain chain = mock(FilterChain.class);

        sut.doFilter(req, res, chain);

        assertThat(res.getStatus()).isEqualTo(HttpServletResponse.SC_UNAUTHORIZED);
        verify(chain, never()).doFilter(req, res);
    }

    @Test
    @DisplayName("올바른 키면 chain 진행 + SecurityContext 인증 세팅")
    void correctKey_passesThrough() throws Exception {
        final AdminApiKeyAuthFilter sut = new AdminApiKeyAuthFilter(EXPECTED_KEY);
        final MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/iot/robots/turtle_small_001/commands");
        req.addHeader(AdminApiKeyAuthFilter.HEADER_NAME, EXPECTED_KEY);
        final MockHttpServletResponse res = new MockHttpServletResponse();
        final FilterChain chain = mock(FilterChain.class);

        sut.doFilter(req, res, chain);

        assertThat(res.getStatus()).isEqualTo(HttpServletResponse.SC_OK);
        verify(chain, times(1)).doFilter(req, res);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
        assertThat(SecurityContextHolder.getContext().getAuthentication().isAuthenticated()).isTrue();
    }

    @Test
    @DisplayName("빈 헤더 값도 401")
    void blankKey_returns401() throws Exception {
        final AdminApiKeyAuthFilter sut = new AdminApiKeyAuthFilter(EXPECTED_KEY);
        final MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/iot/robots/turtle_small_001/commands");
        req.addHeader(AdminApiKeyAuthFilter.HEADER_NAME, "");
        final MockHttpServletResponse res = new MockHttpServletResponse();
        final FilterChain chain = mock(FilterChain.class);

        sut.doFilter(req, res, chain);

        assertThat(res.getStatus()).isEqualTo(HttpServletResponse.SC_UNAUTHORIZED);
        verify(chain, never()).doFilter(req, res);
    }
}
