package kr.echoturtle.chatmedia.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * IotApiKeyAuthFilter 단위 테스트.
 *
 * <p>X-IoT-API-Key 헤더 검증 로직(상수시간 비교, GET 스킵, 401 응답) 을 검증한다.</p>
 *
 * @since 2026-05
 */
@DisplayName("IotApiKeyAuthFilter")
class IotApiKeyAuthFilterTest {

    private static final String VALID_KEY = "test-api-key-123";
    private IotApiKeyAuthFilter filter;
    private FilterChain filterChain;

    @BeforeEach
    void setUp() {
        this.filter = new IotApiKeyAuthFilter(VALID_KEY);
        this.filterChain = mock(FilterChain.class);
        SecurityContextHolder.clearContext();
    }

    @Nested
    @DisplayName("shouldNotFilter")
    class ShouldNotFilter {

        @Test
        @DisplayName("Happy: GET 요청은 필터를 건너뛴다")
        void get_skipsFilter() {
            final MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/iot/media/binary");
            assertThat(filter.shouldNotFilter(request)).isTrue();
        }

        @Test
        @DisplayName("Happy: HEAD 요청은 필터를 건너뛴다")
        void head_skipsFilter() {
            final MockHttpServletRequest request = new MockHttpServletRequest("HEAD", "/api/v1/iot/media/binary");
            assertThat(filter.shouldNotFilter(request)).isTrue();
        }

        @Test
        @DisplayName("Edge: POST 요청은 필터를 통과한다")
        void post_doesNotSkip() {
            final MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/iot/media/presigned");
            assertThat(filter.shouldNotFilter(request)).isFalse();
        }
    }

    @Nested
    @DisplayName("doFilterInternal — 인증 성공")
    class AuthSuccess {

        @Test
        @DisplayName("Happy: 올바른 API key 로 POST 요청 시 SecurityContext 에 IotDeviceAuthentication 이 세팅된다")
        void correctKey_setsAuthentication() throws Exception {
            final MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/iot/media/presigned");
            request.addHeader(IotApiKeyAuthFilter.HEADER_NAME, VALID_KEY);
            final MockHttpServletResponse response = new MockHttpServletResponse();

            filter.doFilterInternal(request, response, filterChain);

            assertThat(response.getStatus()).isEqualTo(HttpServletResponse.SC_OK);
            assertThat(SecurityContextHolder.getContext().getAuthentication())
                    .isInstanceOf(IotApiKeyAuthFilter.IotDeviceAuthentication.class);
            assertThat(SecurityContextHolder.getContext().getAuthentication().isAuthenticated()).isTrue();
            verify(filterChain).doFilter(request, response);
        }
    }

    @Nested
    @DisplayName("doFilterInternal — 인증 실패")
    class AuthFailure {

        @Test
        @DisplayName("Negative: 헤더 누락 시 401 응답 반환, FilterChain 미호출")
        void missingHeader_returns401() throws Exception {
            final MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/iot/media/presigned");
            final MockHttpServletResponse response = new MockHttpServletResponse();

            filter.doFilterInternal(request, response, filterChain);

            assertThat(response.getStatus()).isEqualTo(HttpServletResponse.SC_UNAUTHORIZED);
            verifyNoInteractions(filterChain);
        }

        @Test
        @DisplayName("Negative: 빈 헤더 값 시 401 응답 반환")
        void blankHeader_returns401() throws Exception {
            final MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/iot/media/presigned");
            request.addHeader(IotApiKeyAuthFilter.HEADER_NAME, "   ");
            final MockHttpServletResponse response = new MockHttpServletResponse();

            filter.doFilterInternal(request, response, filterChain);

            assertThat(response.getStatus()).isEqualTo(HttpServletResponse.SC_UNAUTHORIZED);
            verifyNoInteractions(filterChain);
        }

        @Test
        @DisplayName("Negative: 잘못된 API key 시 401 응답 반환")
        void wrongKey_returns401() throws Exception {
            final MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/iot/media/presigned");
            request.addHeader(IotApiKeyAuthFilter.HEADER_NAME, "wrong-key");
            final MockHttpServletResponse response = new MockHttpServletResponse();

            filter.doFilterInternal(request, response, filterChain);

            assertThat(response.getStatus()).isEqualTo(HttpServletResponse.SC_UNAUTHORIZED);
            verifyNoInteractions(filterChain);
        }

        @Test
        @DisplayName("Edge: expectedApiKey 가 비어있는 경우 항상 401 반환")
        void emptyExpectedKey_returns401ForAnyRequest() throws Exception {
            final IotApiKeyAuthFilter emptyKeyFilter = new IotApiKeyAuthFilter("");
            final MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/iot/media/presigned");
            request.addHeader(IotApiKeyAuthFilter.HEADER_NAME, "any-value");
            final MockHttpServletResponse response = new MockHttpServletResponse();

            emptyKeyFilter.doFilterInternal(request, response, filterChain);

            assertThat(response.getStatus()).isEqualTo(HttpServletResponse.SC_UNAUTHORIZED);
            verifyNoInteractions(filterChain);
        }
    }

    @Nested
    @DisplayName("IotDeviceAuthentication")
    class IotDeviceAuthenticationTest {

        @Test
        @DisplayName("Happy: authorized() 팩토리 메서드로 생성된 객체는 ROLE_IOT_DEVICE 권한을 가진다")
        void authorized_hasRoleIotDevice() {
            final IotApiKeyAuthFilter.IotDeviceAuthentication auth =
                    IotApiKeyAuthFilter.IotDeviceAuthentication.authorized();

            assertThat(auth.isAuthenticated()).isTrue();
            assertThat(auth.getAuthorities())
                    .extracting(a -> a.getAuthority())
                    .containsExactly("ROLE_IOT_DEVICE");
            assertThat(auth.getPrincipal()).isEqualTo("iot-device");
            assertThat(auth.getCredentials()).isEqualTo("N/A");
        }
    }
}
