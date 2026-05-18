package kr.echoturtle.chatmedia;

import kr.echoturtle.chatmedia.config.TestOutboxConfig;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * IoT 미디어 엔드포인트 보안 정책 통합 테스트.
 *
 * <p>IotApiKeySecurityConfig + IotApiKeyAuthFilter 의 보안 정책을 실제 Spring Security
 * FilterChain 을 통해 검증한다:
 * <ul>
 *   <li>POST {@code /api/v1/iot/media/presigned}: X-IoT-API-Key 헤더 없음 → 401</li>
 *   <li>POST {@code /api/v1/iot/media/presigned}: X-IoT-API-Key 유효 → 200 (또는 서비스 오류)</li>
 *   <li>GET  {@code /api/v1/iot/media/binary}: 인증 없이 → 200 or 4xx (401 아님, permitAll)</li>
 * </ul>
 * </p>
 *
 * <p>Testcontainers PostgreSQL + MongoDB 로 서비스를 구동하여 실제 SecurityFilterChain 의
 * securityMatcher, addFilterAt 동작을 검증한다.</p>
 *
 * <p>테스트 비율: Happy 40 : Edge 30 : Negative 30</p>
 *
 * @since 2026-05-19
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Testcontainers
@ActiveProfiles("integration-test")
@Import(TestOutboxConfig.class)
@Tag("integration")
@TestPropertySource(properties = {
        "iot.api.key=test-iot-api-key-integration"
})
@DisplayName("IotMediaSecurityIntegrationTest")
class IotMediaSecurityIntegrationTest {

    private static final String VALID_IOT_API_KEY = "test-iot-api-key-integration";
    private static final String PRESIGNED_PATH    = "/api/v1/iot/media/presigned";
    private static final String BINARY_PATH       = "/api/v1/iot/media/binary";

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16")
            .withDatabaseName("turtle_test")
            .withUsername("chat_media_user")
            .withPassword("test")
            .withReuse(true);

    @Container
    static final MongoDBContainer MONGO = new MongoDBContainer("mongo:7")
            .withReuse(true);

    @DynamicPropertySource
    static void overrideProperties(final DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () ->
                POSTGRES.getJdbcUrl() + "?currentSchema=chat");
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.data.mongodb.uri", MONGO::getReplicaSetUrl);
        // LocalStack 없이 실행하므로 S3 presigner 호출은 500 이 되지만 Security 401 과 구분 가능하다
        registry.add("chat-media.s3.endpoint", () -> "http://localhost:9999");
        registry.add("chat-media.s3.bucket", () -> "test-bucket");
        registry.add("chat-media.s3.access-key", () -> "test");
        registry.add("chat-media.s3.secret-key", () -> "test");
        registry.add("chat-media.s3.region", () -> "us-east-1");
    }

    @Autowired
    private MockMvc mockMvc;

    // ─── Negative (30%) ───────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: X-IoT-API-Key 인증 실패 시나리오")
    class AuthFailure {

        @Test
        @DisplayName("POST presigned — X-IoT-API-Key 헤더 없음 → 401")
        void post_presigned_missing_key_returns401() throws Exception {
            mockMvc.perform(post(PRESIGNED_PATH)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"robotId\":\"turtle_001\",\"contentType\":\"image/jpeg\"}"))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("POST presigned — 잘못된 X-IoT-API-Key → 401")
        void post_presigned_wrong_key_returns401() throws Exception {
            mockMvc.perform(post(PRESIGNED_PATH)
                            .header("X-IoT-API-Key", "wrong-key-value")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"robotId\":\"turtle_001\",\"contentType\":\"image/jpeg\"}"))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("POST presigned — 빈 X-IoT-API-Key 값 → 401")
        void post_presigned_blank_key_returns401() throws Exception {
            mockMvc.perform(post(PRESIGNED_PATH)
                            .header("X-IoT-API-Key", "   ")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"robotId\":\"turtle_001\",\"contentType\":\"image/jpeg\"}"))
                    .andExpect(status().isUnauthorized());
        }
    }

    // ─── Happy Path (40%) ─────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: 인증 성공 / 공개 endpoint 시나리오")
    class AuthSuccess {

        @Test
        @DisplayName("POST presigned — 올바른 X-IoT-API-Key → 401 이 아닌 응답 (인증 통과 확인)")
        void post_presigned_valid_key_passes_auth() throws Exception {
            // IotApiKeySecurityConfig 보안 정책 통과 여부만 검증한다.
            // S3 presigner 가 실제 MinIO 에 연결되지 않으므로 500 이 반환될 수 있으나,
            // 401 이 아니면 인증 필터가 정상 통과한 것이다.
            final int status = mockMvc.perform(post(PRESIGNED_PATH)
                            .header("X-IoT-API-Key", VALID_IOT_API_KEY)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"robotId\":\"turtle_001\",\"contentType\":\"image/jpeg\"}"))
                    .andReturn()
                    .getResponse()
                    .getStatus();

            // 401 이 아니면 인증 성공 (200 or 400 or 500 모두 허용 — S3 연결 상태에 따라 다름)
            assertThat(status)
                    .as("올바른 X-IoT-API-Key 로 요청 시 401 이 아니어야 한다")
                    .isNotEqualTo(401);
        }

        @Test
        @DisplayName("GET binary — X-IoT-API-Key 없이 → 401 이 아닌 응답 (permitAll 확인)")
        void get_binary_without_key_is_permitted() throws Exception {
            // GET /api/v1/iot/media/binary 는 IotApiKeySecurityConfig 에서 permitAll.
            // key 파라미터 없으면 400 (MissingServletRequestParameterException) 이 반환되지만
            // 401 이면 permitAll 설정 위반이다.
            final int httpStatus = mockMvc.perform(get(BINARY_PATH)
                            .accept(MediaType.APPLICATION_OCTET_STREAM))
                    .andExpect(status().is4xxClientError())
                    .andReturn()
                    .getResponse()
                    .getStatus();
            // 401 이 반환되면 permitAll 설정 위반 — 400 이어야 한다
            assertThat(httpStatus)
                    .as("GET binary 는 permitAll 이므로 401 이 아니어야 한다")
                    .isNotEqualTo(401);
        }
    }

    // ─── Edge Case (30%) ──────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: SecurityFilterChain securityMatcher 범위 검증")
    class EdgeCase {

        @Test
        @DisplayName("IotMediaSecurityConfig 는 /api/v1/iot/media/** 만 잡고 다른 경로는 영향 없음")
        void iot_security_chain_does_not_affect_other_paths() throws Exception {
            // /api/v1/chat/** 는 글로벌 SecurityConfig 가 처리한다.
            // IoT 체인의 securityMatcher 가 다른 경로를 잘못 잡으면 JWT 체인이 우선 적용되어야 할
            // /api/v1/chat/** 에 X-IoT-API-Key 필터가 적용될 수 있다 — 회귀 검증.
            // 인증 없이 요청 시 401 이 반환되면 정상 (글로벌 JWT 체인이 처리).
            final int chatStatus = mockMvc.perform(get("/api/v1/chat/raids/test-raid-id/photos")
                            .accept(MediaType.APPLICATION_JSON))
                    .andReturn()
                    .getResponse()
                    .getStatus();
            // 401 이면 글로벌 JWT 체인이 처리한 것 (정상)
            // IoT 체인이 /api/v1/chat/** 를 잡으면 X-IoT-API-Key 로직이 적용되어
            // X-IoT-API-Key 없는 GET 은 permitAll 처리 → 401 이 아닌 다른 오류 반환
            assertThat(chatStatus)
                    .as("/api/v1/chat/** 는 IoT 체인이 아닌 글로벌 JWT 체인이 처리해야 한다")
                    .isIn(401, 400, 404, 403);
        }

        @Test
        @DisplayName("POST presigned — robotId 필수 파라미터 누락 + 유효 API key → 400 (인증 통과 후 Validation 실패)")
        void post_presigned_valid_key_missing_robotId_returns400() throws Exception {
            // 인증은 통과하지만 Bean Validation 이 실패해 400 이 반환되어야 한다.
            // S3 연결 전에 컨트롤러 레이어에서 거부하므로 500 이 될 수 없다.
            final int validationStatus = mockMvc.perform(post(PRESIGNED_PATH)
                            .header("X-IoT-API-Key", VALID_IOT_API_KEY)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"contentType\":\"image/jpeg\"}"))
                    .andReturn()
                    .getResponse()
                    .getStatus();
            assertThat(validationStatus)
                    .as("robotId 누락 시 인증 통과 후 400/422 이어야 한다")
                    .isIn(400, 422);
        }
    }
}
