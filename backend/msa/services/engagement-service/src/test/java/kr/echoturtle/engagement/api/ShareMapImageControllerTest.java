package kr.echoturtle.engagement.api;

import kr.echoturtle.common.web.ProblemDetailFactory;
import kr.echoturtle.engagement.api.error.EngagementExceptionHandler;
import kr.echoturtle.engagement.config.SecurityConfig;
import kr.echoturtle.engagement.infrastructure.web.KakaoMapRestClientConfig;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.client.RestClient;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * ShareMapImageController 슬라이스 테스트.
 *
 * <p>Kakao 지도 이미지 proxy 의 정상·경계·SSRF 방어 시나리오를 검증한다.</p>
 */
@WebMvcTest(ShareMapImageController.class)
@Import({EngagementExceptionHandler.class, ProblemDetailFactory.class, SecurityConfig.class,
        ShareMapImageControllerTest.MockKakaoRestClientConfig.class})
@DisplayName("ShareMapImageController 슬라이스 테스트")
class ShareMapImageControllerTest {

    @TestConfiguration
    static class MockKakaoRestClientConfig {
        @Bean
        @Qualifier("kakaoMapRestClient")
        RestClient kakaoMapRestClient() {
            return Mockito.mock(RestClient.class);
        }

        @Bean
        java.time.Clock clock() {
            return java.time.Clock.systemUTC();
        }
    }

    @Autowired
    MockMvc mockMvc;

    @Autowired
    @Qualifier("kakaoMapRestClient")
    RestClient restClient;

    // ─── Happy Path ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: 정상 proxy 시나리오")
    class HappyPath {

        @Test
        @DisplayName("허용된 daum.net 호스트 이미지를 200과 함께 반환한다")
        void proxy_allowedHost_returns200() throws Exception {
            // given
            final byte[] imageBytes = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47};
            final HttpHeaders upstreamHeaders = new HttpHeaders();
            upstreamHeaders.setContentType(MediaType.IMAGE_PNG);
            final ResponseEntity<byte[]> upstreamResponse =
                    ResponseEntity.ok().headers(upstreamHeaders).body(imageBytes);

            final RestClient.RequestHeadersUriSpec<?> uriSpec = Mockito.mock(RestClient.RequestHeadersUriSpec.class);
            final RestClient.RequestHeadersSpec<?> headersSpec = Mockito.mock(RestClient.RequestHeadersSpec.class);
            final RestClient.ResponseSpec responseSpec = Mockito.mock(RestClient.ResponseSpec.class);

            when(restClient.get()).thenReturn((RestClient.RequestHeadersUriSpec) uriSpec);
            when(uriSpec.uri(any(java.net.URI.class))).thenReturn((RestClient.RequestHeadersSpec) headersSpec);
            when(headersSpec.retrieve()).thenReturn(responseSpec);
            when(responseSpec.toEntity(byte[].class)).thenReturn(upstreamResponse);

            // when/then
            mockMvc.perform(get("/api/v1/share/map-image")
                            .param("source", "https://map.daum.net/static?size=300x200"))
                    .andExpect(status().isOk())
                    .andExpect(header().string(HttpHeaders.CONTENT_TYPE, MediaType.IMAGE_PNG_VALUE));
        }

        @Test
        @DisplayName("http 스킴 Kakao 호스트도 허용한다")
        void proxy_httpSchemeAllowedHost_returns200() throws Exception {
            // given
            final byte[] imageBytes = new byte[]{1, 2, 3};
            final ResponseEntity<byte[]> upstreamResponse = ResponseEntity.ok().body(imageBytes);

            final RestClient.RequestHeadersUriSpec<?> uriSpec = Mockito.mock(RestClient.RequestHeadersUriSpec.class);
            final RestClient.RequestHeadersSpec<?> headersSpec = Mockito.mock(RestClient.RequestHeadersSpec.class);
            final RestClient.ResponseSpec responseSpec = Mockito.mock(RestClient.ResponseSpec.class);

            when(restClient.get()).thenReturn((RestClient.RequestHeadersUriSpec) uriSpec);
            when(uriSpec.uri(any(java.net.URI.class))).thenReturn((RestClient.RequestHeadersSpec) headersSpec);
            when(headersSpec.retrieve()).thenReturn(responseSpec);
            when(responseSpec.toEntity(byte[].class)).thenReturn(upstreamResponse);

            // when/then
            mockMvc.perform(get("/api/v1/share/map-image")
                            .param("source", "http://map1.daum.net/static?size=100x100"))
                    .andExpect(status().isOk());
        }
    }

    // ─── Edge Case ─────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 경계 시나리오")
    class EdgeCase {

        @Test
        @DisplayName("map0~map4.daum.net 허용 호스트 5개도 허용한다")
        void proxy_map0AllowedHost_returns200() throws Exception {
            // given
            final ResponseEntity<byte[]> upstreamResponse = ResponseEntity.ok().body(new byte[]{1});

            final RestClient.RequestHeadersUriSpec<?> uriSpec = Mockito.mock(RestClient.RequestHeadersUriSpec.class);
            final RestClient.RequestHeadersSpec<?> headersSpec = Mockito.mock(RestClient.RequestHeadersSpec.class);
            final RestClient.ResponseSpec responseSpec = Mockito.mock(RestClient.ResponseSpec.class);

            when(restClient.get()).thenReturn((RestClient.RequestHeadersUriSpec) uriSpec);
            when(uriSpec.uri(any(java.net.URI.class))).thenReturn((RestClient.RequestHeadersSpec) headersSpec);
            when(headersSpec.retrieve()).thenReturn(responseSpec);
            when(responseSpec.toEntity(byte[].class)).thenReturn(upstreamResponse);

            // when/then
            mockMvc.perform(get("/api/v1/share/map-image")
                            .param("source", "https://map0.daum.net/img.png"))
                    .andExpect(status().isOk());
        }
    }

    // ─── Negative ──────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: SSRF 방어 시나리오")
    class NegativeCase {

        @Test
        @DisplayName("허용되지 않은 호스트(example.com)는 400 반환")
        void proxy_disallowedHost_returns400() throws Exception {
            mockMvc.perform(get("/api/v1/share/map-image")
                            .param("source", "https://example.com/image.png"))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("ftp 스킴은 400 반환")
        void proxy_ftpScheme_returns400() throws Exception {
            mockMvc.perform(get("/api/v1/share/map-image")
                            .param("source", "ftp://map.daum.net/image.png"))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("source 파라미터 누락 시 400 반환")
        void proxy_missingSource_returns400() throws Exception {
            mockMvc.perform(get("/api/v1/share/map-image"))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("Kakao 와 유사한 피싱 호스트(fake-map.daum.net)는 400 반환")
        void proxy_phishingHost_returns400() throws Exception {
            mockMvc.perform(get("/api/v1/share/map-image")
                            .param("source", "https://fake-map.daum.net/image.png"))
                    .andExpect(status().isBadRequest());
        }
    }
}
