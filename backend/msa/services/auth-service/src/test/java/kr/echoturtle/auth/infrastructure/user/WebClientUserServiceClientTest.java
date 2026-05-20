package kr.echoturtle.auth.infrastructure.user;

import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * {@link WebClientUserServiceClient} HTTP serialization 계약 검증 테스트.
 *
 * <p>MockRestServiceServer 를 RestClient.Builder 에 바인딩하여 실제 JSON field name·header 직렬화를
 * 검증한다. Mock 기반 단위 테스트에서 잡히지 않는 contract drift 를 조기에 감지하는 것이 목적이다.</p>
 *
 * <p>검증 대상 contract:</p>
 * <ul>
 *   <li>Request body: {@code guestId}, {@code provider}, {@code externalId}, {@code email}, {@code nickname}</li>
 *   <li>Request header: {@code X-Turtle-Internal-Service: auth-service}</li>
 *   <li>Response body: {@code userId}, {@code role}, {@code accountState}</li>
 * </ul>
 *
 * @since 2026-05-10
 */
@DisplayName("WebClientUserServiceClient HTTP serialization 계약 검증")
class WebClientUserServiceClientTest {

    private MockRestServiceServer server;
    private WebClientUserServiceClient client;

    @BeforeEach
    void setUp() {
        final RestClient.Builder builder = RestClient.builder()
                .baseUrl("http://user-service");
        this.server = MockRestServiceServer.bindTo(builder).build();
        this.client = new WebClientUserServiceClient(builder.build());
    }

    // ── Happy Path (40%) ────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy Path: 정상 요청/응답 직렬화")
    class HappyPath {

        @Test
        @DisplayName("promoteOrCreate 가 보내는 request JSON field 가 Auth canonical contract 와 일치한다")
        void request_jsonFields_areGuestIdAndExternalId() {
            // Given
            final UUID guestId = UUID.randomUUID();
            final UUID expectedUserId = UUID.randomUUID();

            server.expect(requestTo("http://user-service/internal/users/promote"))
                    .andExpect(method(HttpMethod.POST))
                    .andExpect(header("X-Turtle-Internal-Service", "auth-service"))
                    .andExpect(jsonPath("$.guestId").value(guestId.toString()))
                    .andExpect(jsonPath("$.provider").value("KAKAO"))
                    .andExpect(jsonPath("$.externalId").value("kakao-12345"))
                    .andExpect(jsonPath("$.email").value("user@kakao.example"))
                    .andExpect(jsonPath("$.nickname").value("닉네임"))
                    .andRespond(withSuccess("""
                            {"userId": "%s", "role": "USER", "accountState": "REGISTERED", "wasNewlyCreated": true}
                            """.formatted(expectedUserId), MediaType.APPLICATION_JSON));

            // When
            final UserContext result = client.promoteOrCreate(guestId, "KAKAO", "kakao-12345", "user@kakao.example", "닉네임");

            // Then
            server.verify();
            assertThat(result.userId()).isEqualTo(expectedUserId);
        }

        @Test
        @DisplayName("response 의 userId/wasNewlyCreated field 가 UserContext 로 deserialize 된다")
        void response_userId_deserializesIntoUserContext() {
            // Given
            final UUID expectedUserId = UUID.randomUUID();

            server.expect(requestTo("http://user-service/internal/users/promote"))
                    .andExpect(method(HttpMethod.POST))
                    .andRespond(withSuccess("""
                            {"userId": "%s", "role": "USER", "accountState": "REGISTERED", "wasNewlyCreated": false}
                            """.formatted(expectedUserId), MediaType.APPLICATION_JSON));

            // When
            final UserContext result = client.promoteOrCreate(null, "GOOGLE", "google-999", "user@google.example", "테스트");

            // Then
            server.verify();
            assertThat(result.userId()).isEqualTo(expectedUserId);
            assertThat(result.role()).isEqualTo("USER");
            assertThat(result.accountState()).isEqualTo("REGISTERED");
            assertThat(result.wasNewlyCreated()).isFalse();
        }

        @Test
        @DisplayName("getSnapshot 이 GET /internal/users/{userId}/snapshot 을 X-Turtle-Internal-Service 헤더와 함께 호출한다")
        void getSnapshot_callsCorrectEndpointWithHeader() {
            // Given
            final UUID userId = UUID.randomUUID();

            server.expect(requestTo("http://user-service/internal/users/" + userId + "/snapshot"))
                    .andExpect(method(HttpMethod.GET))
                    .andExpect(header("X-Turtle-Internal-Service", "auth-service"))
                    .andRespond(withSuccess("""
                            {"userId": "%s", "role": "USER", "accountState": "REGISTERED", "anonymizedAt": null}
                            """.formatted(userId), MediaType.APPLICATION_JSON));

            // When
            final UserSnapshotContext result = client.getSnapshot(userId);

            // Then
            server.verify();
            assertThat(result.userId()).isEqualTo(userId);
            assertThat(result.role()).isEqualTo("USER");
            assertThat(result.accountState()).isEqualTo("REGISTERED");
            assertThat(result.anonymizedAt()).isNull();
        }
    }

    // ── Edge Case (30%) ─────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge Case: 경계 조건")
    class EdgeCase {

        @Test
        @DisplayName("guestId 가 null 이면 JSON 에 null 로 직렬화된다")
        void request_nullGuestId_serializesAsNull() {
            // Given
            final UUID expectedUserId = UUID.randomUUID();

            server.expect(requestTo("http://user-service/internal/users/promote"))
                    .andExpect(method(HttpMethod.POST))
                    .andExpect(jsonPath("$.guestId").doesNotExist())
                    .andRespond(withSuccess("""
                            {"userId": "%s", "role": "USER", "accountState": "REGISTERED", "wasNewlyCreated": true}
                            """.formatted(expectedUserId), MediaType.APPLICATION_JSON));

            // When
            final UserContext result = client.promoteOrCreate(null, "GOOGLE", "google-001", "user@google.example", "홍길동");

            // Then
            server.verify();
            assertThat(result.userId()).isEqualTo(expectedUserId);
            assertThat(result.wasNewlyCreated()).isTrue();
        }
    }

    // ── Negative Test (30%) ─────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative Test: contract drift 및 오류 상황")
    class NegativeTest {

        @Test
        @DisplayName("response 에 옛 contract 필드 id 만 있고 userId 가 없으면 UserServiceUnavailableException 이 발생한다 (contract drift 즉시 차단)")
        void response_legacyIdField_throwsUnavailableException() {
            // Given — 옛 contract: { "id": "...", "role": "USER", "accountState": "REGISTERED" }
            // userId field 가 없으므로 deserialization 시 PromoteResponse.userId() 가 null 이 된다.
            // 이 상태에서 JWT subject 가 null UUID 로 발급되는 사고를 막기 위해 즉시 예외를 던져야 한다.
            final UUID legacyId = UUID.randomUUID();

            server.expect(requestTo("http://user-service/internal/users/promote"))
                    .andExpect(method(HttpMethod.POST))
                    .andRespond(withSuccess("""
                            {"id": "%s", "role": "USER", "accountState": "REGISTERED"}
                            """.formatted(legacyId), MediaType.APPLICATION_JSON));

            // When / Then
            assertThatThrownBy(() ->
                    client.promoteOrCreate(null, "GOOGLE", "google-002", "user@google.example", "테스터"))
                    .isInstanceOf(UserServiceUnavailableException.class)
                    .hasMessageContaining("userId");

            server.verify();
        }

        @Test
        @DisplayName("response 에 wasNewlyCreated field 가 없으면 UserServiceUnavailableException 이 발생한다 (contract drift fail-closed)")
        void response_missingWasNewlyCreated_throwsUnavailableException() {
            // Given — 구버전 user-service 응답 또는 rolling deploy 중 wasNewlyCreated field 누락 시뮬레이션.
            // Jackson 이 primitive false 로 silent default 하면 기존 사용자로 오판되므로,
            // Boolean wrapper + null 차단으로 즉시 fail-closed 한다.
            final UUID userId = UUID.randomUUID();

            server.expect(requestTo("http://user-service/internal/users/promote"))
                    .andExpect(method(HttpMethod.POST))
                    .andRespond(withSuccess("""
                            {"userId": "%s", "role": "USER", "accountState": "REGISTERED"}
                            """.formatted(userId), MediaType.APPLICATION_JSON));

            // When / Then
            assertThatThrownBy(() ->
                    client.promoteOrCreate(null, "GOOGLE", "google-missing", "user@google.example", "사용자"))
                    .isInstanceOf(UserServiceUnavailableException.class)
                    .hasMessageContaining("wasNewlyCreated");

            server.verify();
        }

        @Test
        @DisplayName("user-service 가 5xx 응답하면 UserServiceUnavailableException 이 발생한다")
        void request_serverError_throwsUnavailableException() {
            // Given
            server.expect(requestTo("http://user-service/internal/users/promote"))
                    .andExpect(method(HttpMethod.POST))
                    .andRespond(withServerError());

            // When / Then
            assertThatThrownBy(() ->
                    client.promoteOrCreate(UUID.randomUUID(), "KAKAO", "kakao-500", "user@kakao.example", "사용자"))
                    .isInstanceOf(UserServiceUnavailableException.class);

            server.verify();
        }

        @Test
        @DisplayName("getSnapshot 이 404 응답받으면 UserServiceUnavailableException 이 발생한다 (fail-closed)")
        void getSnapshot_404_throwsUnavailableException() {
            // Given — 사용자 미존재 또는 익명화 계정
            final UUID userId = UUID.randomUUID();

            server.expect(requestTo("http://user-service/internal/users/" + userId + "/snapshot"))
                    .andExpect(method(HttpMethod.GET))
                    .andRespond(withStatus(HttpStatus.NOT_FOUND));

            // When / Then
            assertThatThrownBy(() -> client.getSnapshot(userId))
                    .isInstanceOf(UserServiceUnavailableException.class)
                    .hasMessageContaining(userId.toString());

            server.verify();
        }

        @Test
        @DisplayName("getSnapshot 이 5xx 응답받으면 UserServiceUnavailableException 이 발생한다")
        void getSnapshot_5xx_throwsUnavailableException() {
            // Given
            final UUID userId = UUID.randomUUID();

            server.expect(requestTo("http://user-service/internal/users/" + userId + "/snapshot"))
                    .andExpect(method(HttpMethod.GET))
                    .andRespond(withServerError());

            // When / Then
            assertThatThrownBy(() -> client.getSnapshot(userId))
                    .isInstanceOf(UserServiceUnavailableException.class);

            server.verify();
        }

        @Test
        @DisplayName("getSnapshot 호출 중 I/O 오류 (timeout/network) 발생 시 UserServiceUnavailableException 으로 변환된다")
        void getSnapshot_ioError_throwsUnavailableException() {
            // Given — RestClient 가 ResourceAccessException 을 던지도록 MockRestServiceServer 가 timeout 을 simulate.
            // 별도 RestClient 빌더로 직접 ClientHttpRequestFactory 를 흉내내기 어려우므로,
            // 실제 IOException 을 던지는 ClientHttpRequestFactory 를 주입하여 검증한다.
            final UUID userId = UUID.randomUUID();
            final org.springframework.http.client.ClientHttpRequestFactory failingFactory =
                    (uri, httpMethod) -> {
                        throw new java.io.IOException("simulated socket timeout");
                    };
            final RestClient failingRestClient = RestClient.builder()
                    .baseUrl("http://user-service")
                    .requestFactory(failingFactory)
                    .build();
            final WebClientUserServiceClient failingClient = new WebClientUserServiceClient(failingRestClient);

            // When / Then
            assertThatThrownBy(() -> failingClient.getSnapshot(userId))
                    .isInstanceOf(UserServiceUnavailableException.class)
                    .hasMessageContaining("I/O");
        }

        @Test
        @DisplayName("promoteOrCreate 호출 중 I/O 오류 (timeout/network) 발생 시 UserServiceUnavailableException 으로 변환된다")
        void promoteOrCreate_ioError_throwsUnavailableException() {
            // Given — IOException 을 던지는 ClientHttpRequestFactory 로 timeout/network 실패 시뮬레이션
            final org.springframework.http.client.ClientHttpRequestFactory failingFactory =
                    (uri, httpMethod) -> {
                        throw new java.io.IOException("simulated connect timeout");
                    };
            final RestClient failingRestClient = RestClient.builder()
                    .baseUrl("http://user-service")
                    .requestFactory(failingFactory)
                    .build();
            final WebClientUserServiceClient failingClient = new WebClientUserServiceClient(failingRestClient);

            // When / Then
            assertThatThrownBy(() ->
                    failingClient.promoteOrCreate(UUID.randomUUID(), "KAKAO", "kakao-io", "user@kakao.example", "사용자"))
                    .isInstanceOf(UserServiceUnavailableException.class)
                    .hasMessageContaining("I/O");
        }
    }
}
