package kr.echoturtle.home.infrastructure.engagement;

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

import java.net.ConnectException;
import java.net.SocketTimeoutException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/**
 * {@link RestClientCumulativeOfficialParticipantCountClient} 단위 테스트.
 *
 * <p>Resilience4j AOP annotation 은 Spring 컨텍스트가 필요하므로,
 * 본 테스트는 {@link RestClient} mock 을 통해 client 핵심 로직
 * (정상 응답/null body/fallback)만 직접 검증한다.
 * Happy : Edge : Negative = 40 : 30 : 30.</p>
 *
 * @since 2026-05-19
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("RestClientCumulativeOfficialParticipantCountClient 단위 테스트")
class RestClientCumulativeOfficialParticipantCountClientTest {

    @Mock
    private RestClient engagementRestClient;

    @Mock
    @SuppressWarnings("rawtypes")
    private RestClient.RequestHeadersUriSpec requestHeadersUriSpec;

    @Mock
    private RestClient.ResponseSpec responseSpec;

    private RestClientCumulativeOfficialParticipantCountClient client;

    @BeforeEach
    void setUp() {
        this.client = new RestClientCumulativeOfficialParticipantCountClient(this.engagementRestClient);
    }

    // ─── Happy Path (40%) ─────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: 정상 응답 시나리오")
    class HappyCase {

        @Test
        @DisplayName("200 응답 — 실값 officialParticipantCount 반환")
        void count_200_실값반환() {
            // given
            final CumulativeOfficialParticipantCountResponse response =
                    new CumulativeOfficialParticipantCountResponse(500L);
            stubRestClient(response);

            // when
            final long result = client.count();

            // then
            assertThat(result).isEqualTo(500L);
        }

        @Test
        @DisplayName("200 응답 — count=0 이어도 0 반환")
        void count_200_count_zero() {
            // given
            final CumulativeOfficialParticipantCountResponse response =
                    new CumulativeOfficialParticipantCountResponse(0L);
            stubRestClient(response);

            // when
            final long result = client.count();

            // then
            assertThat(result).isEqualTo(0L);
        }
    }

    // ─── Edge Case (30%) ──────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 경계 시나리오")
    class EdgeCase {

        @Test
        @DisplayName("응답 body 가 null 이면 0 반환")
        void count_null_body_반환_0() {
            // given
            stubRestClient(null);

            // when
            final long result = client.count();

            // then
            assertThat(result).isEqualTo(0L);
        }

        @Test
        @DisplayName("fallbackCount 직접 호출 — 0 반환")
        void fallbackCount_직접호출_0() {
            // given
            final RuntimeException cause = new RuntimeException("서킷 오픈");

            // when
            final long result = client.fallbackCount(cause);

            // then
            assertThat(result).isEqualTo(0L);
        }
    }

    // ─── Negative (30%) ───────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: 장애 시나리오 (fallback)")
    class NegativeCase {

        @Test
        @DisplayName("5xx 예외 — fallbackCount 로 0 반환")
        void count_5xx_fallback_0() {
            // given
            final HttpServerErrorException serverError =
                    HttpServerErrorException.create(HttpStatus.INTERNAL_SERVER_ERROR, "Server Error",
                            null, null, null);

            // when — fallback 직접 검증
            final long result = client.fallbackCount(serverError);

            // then
            assertThat(result).isEqualTo(0L);
        }

        @Test
        @DisplayName("SocketTimeoutException — fallbackCount 로 0 반환")
        void count_timeout_fallback_0() {
            // given
            final SocketTimeoutException timeout = new SocketTimeoutException("Read timed out");

            // when
            final long result = client.fallbackCount(timeout);

            // then
            assertThat(result).isEqualTo(0L);
        }

        @Test
        @DisplayName("ConnectException — fallbackCount 로 0 반환")
        void count_connectException_fallback_0() {
            // given
            final ConnectException connectionRefused = new ConnectException("Connection refused");

            // when
            final long result = client.fallbackCount(connectionRefused);

            // then
            assertThat(result).isEqualTo(0L);
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private void stubRestClient(final CumulativeOfficialParticipantCountResponse response) {
        when(engagementRestClient.get()).thenReturn(requestHeadersUriSpec);
        when(requestHeadersUriSpec.uri(anyString())).thenReturn(requestHeadersUriSpec);
        when(requestHeadersUriSpec.retrieve()).thenReturn(responseSpec);
        when(responseSpec.body(CumulativeOfficialParticipantCountResponse.class)).thenReturn(response);
    }
}
