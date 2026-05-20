package kr.echoturtle.chatmedia.infrastructure.projection;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.WireMock;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.List;
import java.util.UUID;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * RestClientUserServiceInternalClient WireMock 기반 HTTP 단위 테스트.
 *
 * <p>테스트 비율: Happy 40 : Edge 30 : Negative 30</p>
 *
 * @since 2026-05-19
 */
@DisplayName("RestClientUserServiceInternalClient")
class RestClientUserServiceInternalClientTest {

    private WireMockServer wireMock;
    private RestClientUserServiceInternalClient client;

    @BeforeEach
    void setUp() {
        this.wireMock = new WireMockServer(WireMockConfiguration.wireMockConfig().dynamicPort());
        this.wireMock.start();
        WireMock.configureFor("localhost", this.wireMock.port());

        final SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(1_000);
        factory.setReadTimeout(500);

        final RestClient restClient = RestClient.builder()
                .requestFactory(factory)
                .baseUrl("http://localhost:" + this.wireMock.port())
                .defaultHeader("X-Turtle-Internal-Service", "chat-media-service")
                .build();

        this.client = new RestClientUserServiceInternalClient(restClient);
    }

    @AfterEach
    void tearDown() {
        this.wireMock.stop();
    }

    // ─────────────────────────────────────────────────────────────────
    // Happy Path
    // ─────────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy Path")
    class HappyPath {

        @Test
        @DisplayName("200 응답 + nickname 있는 응답 → UploaderProfileSnapshot 목록 반환")
        void findAllByIdIn_200WithNickname_returnsSnapshots() {
            // Given
            final UUID userId = UUID.fromString("550e8400-e29b-41d4-a716-446655440000");
            wireMock.stubFor(post(urlEqualTo("/internal/users/summary/batch"))
                    .willReturn(aResponse()
                            .withStatus(200)
                            .withHeader("Content-Type", MediaType.APPLICATION_JSON_VALUE)
                            .withBody("""
                                    {
                                      "summaries": [
                                        {
                                          "id": "550e8400-e29b-41d4-a716-446655440000",
                                          "accountState": "REGISTERED",
                                          "role": "USER",
                                          "nickname": "테스터"
                                        }
                                      ]
                                    }
                                    """)));

            // When
            final List<UploaderProfileSnapshot> result = client.findAllByIdIn(List.of(userId));

            // Then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).userId()).isEqualTo(userId);
            assertThat(result.get(0).nickname()).isEqualTo("테스터");
            assertThat(result.get(0).profileImageUrl()).isNull();
        }

        @Test
        @DisplayName("200 응답 + 복수 사용자 → 모든 snapshot 반환")
        void findAllByIdIn_200WithMultipleUsers_returnsAllSnapshots() {
            // Given
            final UUID userId1 = UUID.fromString("550e8400-e29b-41d4-a716-446655440001");
            final UUID userId2 = UUID.fromString("550e8400-e29b-41d4-a716-446655440002");
            wireMock.stubFor(post(urlEqualTo("/internal/users/summary/batch"))
                    .willReturn(aResponse()
                            .withStatus(200)
                            .withHeader("Content-Type", MediaType.APPLICATION_JSON_VALUE)
                            .withBody("""
                                    {
                                      "summaries": [
                                        {"id": "550e8400-e29b-41d4-a716-446655440001", "accountState": "REGISTERED", "role": "USER", "nickname": "사용자A"},
                                        {"id": "550e8400-e29b-41d4-a716-446655440002", "accountState": "REGISTERED", "role": "USER", "nickname": "사용자B"}
                                      ]
                                    }
                                    """)));

            // When
            final List<UploaderProfileSnapshot> result = client.findAllByIdIn(List.of(userId1, userId2));

            // Then
            assertThat(result).hasSize(2);
        }

        @Test
        @DisplayName("200 응답 + nickname null 사용자 → snapshot 포함(nickname null)")
        void findAllByIdIn_200WithNullNickname_returnsSnapshotWithNullNickname() {
            // Given
            final UUID userId = UUID.fromString("550e8400-e29b-41d4-a716-446655440003");
            wireMock.stubFor(post(urlEqualTo("/internal/users/summary/batch"))
                    .willReturn(aResponse()
                            .withStatus(200)
                            .withHeader("Content-Type", MediaType.APPLICATION_JSON_VALUE)
                            .withBody("""
                                    {
                                      "summaries": [
                                        {"id": "550e8400-e29b-41d4-a716-446655440003", "accountState": "REGISTERED", "role": "USER", "nickname": null}
                                      ]
                                    }
                                    """)));

            // When
            final List<UploaderProfileSnapshot> result = client.findAllByIdIn(List.of(userId));

            // Then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).nickname()).isNull();
        }

        @Test
        @DisplayName("X-Turtle-Internal-Service 헤더가 요청에 포함된다")
        void findAllByIdIn_requestIncludesInternalServiceHeader() {
            // Given
            final UUID userId = UUID.fromString("550e8400-e29b-41d4-a716-446655440004");
            wireMock.stubFor(post(urlEqualTo("/internal/users/summary/batch"))
                    .willReturn(aResponse()
                            .withStatus(200)
                            .withHeader("Content-Type", MediaType.APPLICATION_JSON_VALUE)
                            .withBody("{\"summaries\":[]}")));

            // When
            client.findAllByIdIn(List.of(userId));

            // Then
            wireMock.verify(postRequestedFor(urlEqualTo("/internal/users/summary/batch"))
                    .withHeader("X-Turtle-Internal-Service", WireMock.equalTo("chat-media-service")));
        }
    }

    // ─────────────────────────────────────────────────────────────────
    // Edge Case
    // ─────────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge Case")
    class EdgeCase {

        @Test
        @DisplayName("200 응답 + 빈 summaries → 빈 목록 반환")
        void findAllByIdIn_200WithEmptySummaries_returnsEmptyList() {
            // Given
            final UUID userId = UUID.randomUUID();
            wireMock.stubFor(post(urlEqualTo("/internal/users/summary/batch"))
                    .willReturn(aResponse()
                            .withStatus(200)
                            .withHeader("Content-Type", MediaType.APPLICATION_JSON_VALUE)
                            .withBody("{\"summaries\":[]}")));

            // When
            final List<UploaderProfileSnapshot> result = client.findAllByIdIn(List.of(userId));

            // Then
            assertThat(result).isEmpty();
        }
    }

    // ─────────────────────────────────────────────────────────────────
    // Negative Case
    // ─────────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative Case")
    class NegativeCase {

        @Test
        @DisplayName("404 응답 → RestClientException throw")
        void findAllByIdIn_404_throwsRestClientException() {
            // Given
            final UUID userId = UUID.randomUUID();
            wireMock.stubFor(post(urlEqualTo("/internal/users/summary/batch"))
                    .willReturn(aResponse().withStatus(404)));

            // When & Then
            assertThatThrownBy(() -> client.findAllByIdIn(List.of(userId)))
                    .isInstanceOf(RestClientException.class);
        }

        @Test
        @DisplayName("500 응답 → RestClientException throw")
        void findAllByIdIn_500_throwsRestClientException() {
            // Given
            final UUID userId = UUID.randomUUID();
            wireMock.stubFor(post(urlEqualTo("/internal/users/summary/batch"))
                    .willReturn(aResponse().withStatus(500)));

            // When & Then
            assertThatThrownBy(() -> client.findAllByIdIn(List.of(userId)))
                    .isInstanceOf(RestClientException.class);
        }

        @Test
        @DisplayName("503 응답 → RestClientException throw")
        void findAllByIdIn_503_throwsRestClientException() {
            // Given
            final UUID userId = UUID.randomUUID();
            wireMock.stubFor(post(urlEqualTo("/internal/users/summary/batch"))
                    .willReturn(aResponse().withStatus(503)));

            // When & Then
            assertThatThrownBy(() -> client.findAllByIdIn(List.of(userId)))
                    .isInstanceOf(RestClientException.class);
        }
    }
}
