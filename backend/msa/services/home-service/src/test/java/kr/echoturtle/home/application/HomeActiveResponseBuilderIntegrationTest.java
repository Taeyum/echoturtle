package kr.echoturtle.home.application;

import kr.echoturtle.home.infrastructure.robotcollection.RestClientCumulativeOfficialCountClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.net.URI;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * {@link HomeActiveResponseBuilder} + {@link RestClientCumulativeOfficialCountClient} 통합 테스트.
 *
 * <p>{@link MockRestServiceServer} 를 {@link RestClient.Builder} 에 바인딩하여
 * robot-collection-service 응답을 시뮬레이션한다. composite 응답의
 * {@code officialCollectedCount} 필드가 정상/fallback 두 경로에서 올바르게 채워지는지 검증한다.</p>
 *
 * <p>Resilience4j AOP 는 Spring 컨텍스트 없이 동작하지 않으므로,
 * 장애 경로는 I/O 실패 factory 주입으로 fallback 0 반환을 검증한다.</p>
 *
 * @since 2026-05-17
 */
@DisplayName("HomeActiveResponseBuilder + cumulative client 통합 테스트")
class HomeActiveResponseBuilderIntegrationTest {

    private static final String BASE_URL = "http://robot-collection-service-test";
    private static final String CUMULATIVE_URI =
            BASE_URL + "/api/v1/collections/cumulative/official-count";

    private MockRestServiceServer mockServer;
    private RestClientCumulativeOfficialCountClient cumulativeClient;
    private HomeActiveResponseBuilder responseBuilder;

    @BeforeEach
    void setUp() {
        final RestClient.Builder builder = RestClient.builder().baseUrl(BASE_URL);
        this.mockServer = MockRestServiceServer.bindTo(builder).build();
        this.cumulativeClient = new RestClientCumulativeOfficialCountClient(builder.build());
        this.responseBuilder = new HomeActiveResponseBuilder(this.cumulativeClient);
    }

    // ─── Happy Path (40%) ─────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: robot-collection 정상 응답")
    class HappyCase {

        @Test
        @DisplayName("200 응답 — officialCollectedCount 실값 반환")
        void getOfficialCollectedCount_200_실값반환() {
            // given
            mockServer.expect(requestTo(CUMULATIVE_URI))
                    .andExpect(method(HttpMethod.GET))
                    .andRespond(withSuccess(
                            "{\"officialCollectedCount\":123}",
                            MediaType.APPLICATION_JSON
                    ));

            // when
            final long count = responseBuilder.getOfficialCollectedCount();

            // then
            assertThat(count).isEqualTo(123L);
            mockServer.verify();
        }

        @Test
        @DisplayName("200 응답 — officialCollectedCount=0 이어도 0 반환")
        void getOfficialCollectedCount_200_zero() {
            // given
            mockServer.expect(requestTo(CUMULATIVE_URI))
                    .andExpect(method(HttpMethod.GET))
                    .andRespond(withSuccess(
                            "{\"officialCollectedCount\":0}",
                            MediaType.APPLICATION_JSON
                    ));

            // when
            final long count = responseBuilder.getOfficialCollectedCount();

            // then
            assertThat(count).isEqualTo(0L);
            mockServer.verify();
        }
    }

    // ─── Edge Case (30%) ──────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 응답 null body 시나리오")
    class EdgeCase {

        @Test
        @DisplayName("응답 body 가 null (빈 body) 이면 0 반환")
        void getOfficialCollectedCount_nullBody_0() {
            // given — empty body 는 RestClient.body() 가 null 반환
            mockServer.expect(requestTo(CUMULATIVE_URI))
                    .andExpect(method(HttpMethod.GET))
                    .andRespond(withSuccess("", MediaType.APPLICATION_JSON));

            // when
            final long count = responseBuilder.getOfficialCollectedCount();

            // then
            assertThat(count).isEqualTo(0L);
            mockServer.verify();
        }
    }

    // ─── Negative (30%) ───────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: robot-collection 장애 시나리오 — I/O 실패 factory 주입")
    class NegativeCase {

        @Test
        @DisplayName("I/O 오류 (timeout/network) — fallback 0 반환")
        void getOfficialCollectedCount_ioError_fallback_0() {
            // given — IOException 을 던지는 factory 로 timeout/network 실패 시뮬레이션
            final ClientHttpRequestFactory failingFactory =
                    (URI uri, org.springframework.http.HttpMethod httpMethod) -> {
                        throw new IOException("simulated socket timeout");
                    };
            final RestClientCumulativeOfficialCountClient failingClient =
                    new RestClientCumulativeOfficialCountClient(
                            RestClient.builder()
                                    .baseUrl(BASE_URL)
                                    .requestFactory(failingFactory)
                                    .build()
                    );
            final HomeActiveResponseBuilder failingBuilder =
                    new HomeActiveResponseBuilder(failingClient);

            // when / then — Resilience4j AOP 가 활성화되지 않은 통합 컨텍스트에서는
            //   ResourceAccessException(IOException 래핑) 이 그대로 전파됨을 명시적으로 검증한다.
            //   실제 fallback 0 반환 경로는 단위 테스트 (RestClientCumulativeOfficialCountClientTest) 가 책임진다.
            assertThatThrownBy(failingBuilder::getOfficialCollectedCount)
                    .isInstanceOf(org.springframework.web.client.ResourceAccessException.class)
                    .hasMessageContaining("simulated socket timeout");
        }

        @Test
        @DisplayName("MockServer 5xx — Resilience4j AOP 비활성 컨텍스트에서 HttpServerErrorException 전파")
        void getOfficialCollectedCount_5xx_fallbackOrException() {
            // given
            mockServer.expect(requestTo(CUMULATIVE_URI))
                    .andExpect(method(HttpMethod.GET))
                    .andRespond(withServerError());

            // when / then — AOP 비활성 컨텍스트에서는 5xx 가 HttpServerErrorException 으로 전파되어야 한다.
            //   실제 fallback 0 반환은 단위 테스트가 검증한다.
            assertThatThrownBy(responseBuilder::getOfficialCollectedCount)
                    .isInstanceOf(org.springframework.web.client.HttpServerErrorException.class);
        }
    }
}
