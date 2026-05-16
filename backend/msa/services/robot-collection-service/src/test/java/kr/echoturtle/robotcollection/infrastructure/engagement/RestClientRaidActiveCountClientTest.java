package kr.echoturtle.robotcollection.infrastructure.engagement;

import kr.echoturtle.robotcollection.infrastructure.engagement.dto.RaidActiveCountClientResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/**
 * {@link RestClientRaidActiveCountClient} 단위 테스트.
 *
 * <p>Resilience4j AOP annotation 은 Spring 컨텍스트가 필요하므로,
 * 본 테스트는 {@link RestClient} mock 을 통해 client 핵심 로직(정상 응답/null body/fallback)만 직접 검증한다.
 * Happy : Edge : Negative = 40 : 30 : 30.</p>
 *
 * @since 2026-05-16
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("RestClientRaidActiveCountClient 단위 테스트")
class RestClientRaidActiveCountClientTest {

    @Mock
    private RestClient engagementRestClient;

    @Mock
    @SuppressWarnings("rawtypes")
    private RestClient.RequestHeadersUriSpec requestHeadersUriSpec;

    @Mock
    private RestClient.ResponseSpec responseSpec;

    private RestClientRaidActiveCountClient client;

    @BeforeEach
    void setUp() {
        this.client = new RestClientRaidActiveCountClient(this.engagementRestClient);
    }

    // ─── Happy Path (40%) ─────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: 정상 응답 시나리오")
    class HappyCase {

        @Test
        @DisplayName("200 응답 — 실값 count 반환")
        void countActive_200_실값반환() {
            // given
            final RaidActiveCountClientResponse response =
                    new RaidActiveCountClientResponse("OFFICIAL", 5);
            stubRestClient(response);

            // when
            final int result = client.countActive("OFFICIAL");

            // then
            assertThat(result).isEqualTo(5);
        }

        @Test
        @DisplayName("200 응답 — count=0 이어도 0 반환")
        void countActive_200_count_zero() {
            // given
            final RaidActiveCountClientResponse response =
                    new RaidActiveCountClientResponse("OFFICIAL", 0);
            stubRestClient(response);

            // when
            final int result = client.countActive("OFFICIAL");

            // then
            assertThat(result).isEqualTo(0);
        }
    }

    // ─── Edge Case (30%) ──────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 경계 시나리오")
    class EdgeCase {

        @Test
        @DisplayName("응답 body 가 null 이면 0 반환")
        void countActive_null_body_반환_0() {
            // given
            stubRestClient(null);

            // when
            final int result = client.countActive("OFFICIAL");

            // then
            assertThat(result).isEqualTo(0);
        }

        @Test
        @DisplayName("fallbackCount 직접 호출 — 0 반환")
        void fallbackCount_직접호출_0() {
            // given
            final RuntimeException cause = new RuntimeException("연결 실패");

            // when
            final int result = client.fallbackCount("OFFICIAL", cause);

            // then
            assertThat(result).isEqualTo(0);
        }
    }

    // ─── Negative (30%) ───────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: 장애 시나리오 (fallback)")
    class NegativeCase {

        @Test
        @DisplayName("5xx 예외 — fallbackCount 로 0 반환")
        void countActive_5xx_fallback_0() {
            // given
            final HttpServerErrorException serverError =
                    HttpServerErrorException.create(HttpStatus.INTERNAL_SERVER_ERROR, "Server Error",
                            null, null, null);

            // when — fallback 직접 검증
            final int result = client.fallbackCount("OFFICIAL", serverError);

            // then
            assertThat(result).isEqualTo(0);
        }

        @Test
        @DisplayName("SocketTimeoutException — fallbackCount 로 0 반환")
        void countActive_timeout_fallback_0() {
            // given
            final java.net.SocketTimeoutException timeout =
                    new java.net.SocketTimeoutException("Read timed out");

            // when
            final int result = client.fallbackCount("OFFICIAL", timeout);

            // then
            assertThat(result).isEqualTo(0);
        }

        @Test
        @DisplayName("ConnectException — fallbackCount 로 0 반환")
        void countActive_connectException_fallback_0() {
            // given
            final java.net.ConnectException connectionRefused =
                    new java.net.ConnectException("Connection refused");

            // when
            final int result = client.fallbackCount("OFFICIAL", connectionRefused);

            // then
            assertThat(result).isEqualTo(0);
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private void stubRestClient(final RaidActiveCountClientResponse response) {
        when(engagementRestClient.get()).thenReturn(requestHeadersUriSpec);
        when(requestHeadersUriSpec.uri(anyString(), any(Object[].class)))
                .thenReturn(requestHeadersUriSpec);
        when(requestHeadersUriSpec.retrieve()).thenReturn(responseSpec);
        when(responseSpec.body(RaidActiveCountClientResponse.class)).thenReturn(response);
    }
}
