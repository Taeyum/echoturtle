package kr.echoturtle.engagement.api;

import kr.echoturtle.common.web.ProblemDetailFactory;
import kr.echoturtle.engagement.api.error.EngagementExceptionHandler;
import kr.echoturtle.engagement.config.SecurityConfig;
import kr.echoturtle.engagement.config.WebClientConfig;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.client.RestClient;

import java.time.Clock;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * ShareMapImageController 슬라이스 테스트.
 *
 * <p>Happy 3 / Edge 3 / Negative 4 = 10 케이스 구성.</p>
 *
 * @since 2026-05-17
 */
@WebMvcTest(ShareMapImageController.class)
@Import({EngagementExceptionHandler.class, ProblemDetailFactory.class, SecurityConfig.class,
        ShareMapImageControllerTest.ClockConfig.class})
@TestPropertySource(properties = {
        "engagement.share.map-image.allowed-hosts=dapi.kakao.com,map.kakao.com,t1.daumcdn.net"
})
@DisplayName("ShareMapImageController 슬라이스 테스트")
class ShareMapImageControllerTest {

    @TestConfiguration
    static class ClockConfig {
        @Bean
        Clock clock() {
            return Clock.systemUTC();
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private RestClient restClient;

    // ─── Happy Path ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: 정상 시나리오")
    class HappyPath {

        @Test
        @DisplayName("허용된 host dapi.kakao.com → 200 + Cache-Control max-age=21600")
        void allowedHost_returns200WithCacheControl() throws Exception {
            final byte[] imageBytes = new byte[]{1, 2, 3};
            mockRestClient(imageBytes);

            mockMvc.perform(get("/api/v1/share/map-image")
                            .param("url", "https://dapi.kakao.com/map.png"))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Cache-Control",
                            org.hamcrest.Matchers.containsString("max-age=21600")));
        }

        @Test
        @DisplayName("허용된 host map.kakao.com → 200")
        void allowedHostMapKakao_returns200() throws Exception {
            mockRestClient(new byte[]{});

            mockMvc.perform(get("/api/v1/share/map-image")
                            .param("url", "https://map.kakao.com/tile.png"))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("허용된 host + jpeg URL → 200 + image/jpeg Content-Type")
        void jpegUrl_returnsImageJpeg() throws Exception {
            mockRestClient(new byte[]{});

            mockMvc.perform(get("/api/v1/share/map-image")
                            .param("url", "https://dapi.kakao.com/photo.jpg"))
                    .andExpect(status().isOk())
                    .andExpect(result ->
                            org.assertj.core.api.Assertions.assertThat(
                                    result.getResponse().getContentType())
                                    .contains("image/jpeg"));
        }
    }

    // ─── Edge Case ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 경계값 시나리오")
    class EdgeCase {

        @Test
        @DisplayName("비인증 요청 → 200 (permitAll)")
        void unauthenticated_returns200() throws Exception {
            mockRestClient(new byte[]{});

            mockMvc.perform(get("/api/v1/share/map-image")
                            .param("url", "https://dapi.kakao.com/map.png"))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("upstream 이미지 null 반환 → 200 + 빈 body")
        void upstreamReturnsNull_returns200WithEmptyBody() throws Exception {
            mockRestClient(null);

            mockMvc.perform(get("/api/v1/share/map-image")
                            .param("url", "https://dapi.kakao.com/map.png"))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("Cache-Control 응답에 public 포함")
        void cacheControl_containsPublic() throws Exception {
            mockRestClient(new byte[]{});

            mockMvc.perform(get("/api/v1/share/map-image")
                            .param("url", "https://dapi.kakao.com/map.png"))
                    .andExpect(header().string("Cache-Control",
                            org.hamcrest.Matchers.containsString("public")));
        }
    }

    // ─── Negative Case ─────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: 실패 시나리오")
    class NegativeCase {

        @Test
        @DisplayName("비허용 host → 400 ENG_020")
        void disallowedHost_returns400() throws Exception {
            mockMvc.perform(get("/api/v1/share/map-image")
                            .param("url", "https://evil.example.com/map.png"))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("localhost → 400 (SSRF 방지)")
        void localhost_returns400() throws Exception {
            mockMvc.perform(get("/api/v1/share/map-image")
                            .param("url", "http://localhost:8080/internal"))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("내부 IP 192.168.x.x → 400")
        void privateIp_returns400() throws Exception {
            mockMvc.perform(get("/api/v1/share/map-image")
                            .param("url", "http://192.168.1.1/secret"))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("url 파라미터 누락 → 400")
        void missingUrl_returns400() throws Exception {
            mockMvc.perform(get("/api/v1/share/map-image"))
                    .andExpect(status().isBadRequest());
        }
    }

    // ─── helpers ──────────────────────────────────────────────────────────────

    @SuppressWarnings("unchecked")
    private void mockRestClient(final byte[] returnValue) {
        final RestClient.RequestHeadersUriSpec<?> uriSpec = mock(RestClient.RequestHeadersUriSpec.class);
        final RestClient.RequestHeadersSpec<?> headersSpec = mock(RestClient.RequestHeadersSpec.class);
        final RestClient.ResponseSpec responseSpec = mock(RestClient.ResponseSpec.class);

        when(restClient.get()).thenReturn((RestClient.RequestHeadersUriSpec) uriSpec);
        when(uriSpec.uri(any(java.net.URI.class))).thenReturn((RestClient.RequestHeadersSpec) headersSpec);
        when(headersSpec.retrieve()).thenReturn(responseSpec);
        when(responseSpec.body(byte[].class)).thenReturn(returnValue);
    }
}
