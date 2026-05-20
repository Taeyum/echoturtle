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
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * 채팅 메시지 endpoint 보안 정책 통합 테스트.
 *
 * <p>SecurityConfig 의 authorizeHttpRequests 화이트리스트 동작을 실제 Spring Security
 * FilterChain 을 통해 검증한다. 비로그인 GET messages 와 GET photos 는 permitAll 로
 * 통과하고, POST messages 는 인증을 요구한다.</p>
 *
 * <p>본 IT 는 controller 단위 테스트가 검증하지 못하는 SecurityFilterChain
 * (TrustedHeaderAuthFilter + authorizeHttpRequests) 의 실제 인증 분기를 검증한다.</p>
 *
 * <p>테스트 비율: Happy 75 : Negative 25 (보안 정책 검증 중심).</p>
 *
 * @since 2026-05-21
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Testcontainers
@ActiveProfiles("integration-test")
@Import(TestOutboxConfig.class)
@Tag("integration")
@DisplayName("ChatMessageSecurityIntegrationTest")
class ChatMessageSecurityIntegrationTest {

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
                POSTGRES.getJdbcUrl() + "?currentSchema=chat&reWriteBatchedInserts=true");
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.data.mongodb.uri", MONGO::getReplicaSetUrl);
    }

    @Autowired
    private MockMvc mockMvc;

    // ─── Happy Path (75%) ─────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: 비로그인 read 허용 검증")
    class HappyPath {

        @Test
        @DisplayName("GET messages — 비로그인 → 401/403 이 아닌 응답 (permitAll)")
        void get_messages_anonymous_passes_security() throws Exception {
            final String raidId = UUID.randomUUID().toString();

            final int status = mockMvc.perform(get("/api/v1/chat/raids/" + raidId + "/messages")
                            .accept(MediaType.APPLICATION_JSON))
                    .andReturn()
                    .getResponse()
                    .getStatus();

            assertThat(status)
                    .as("비로그인 GET messages 는 permitAll 이므로 401/403 이 아니어야 한다")
                    .isNotIn(401, 403);
        }

        @Test
        @DisplayName("GET messages — trusted header (USER) 주입 → 401/403 이 아닌 응답")
        void get_messages_authenticated_passes_security() throws Exception {
            final String raidId = UUID.randomUUID().toString();
            final String userId = UUID.randomUUID().toString();

            final int status = mockMvc.perform(get("/api/v1/chat/raids/" + raidId + "/messages")
                            .header("X-User-Id", userId)
                            .header("X-User-Role", "USER")
                            .header("X-Account-State", "REGISTERED")
                            .accept(MediaType.APPLICATION_JSON))
                    .andReturn()
                    .getResponse()
                    .getStatus();

            assertThat(status)
                    .as("인증된 GET messages 는 401/403 이 아니어야 한다")
                    .isNotIn(401, 403);
        }

        @Test
        @DisplayName("GET photos — 비로그인 → 401/403 이 아닌 응답 (기존 permitAll 회귀 확인)")
        void get_photos_anonymous_passes_security() throws Exception {
            final String raidId = UUID.randomUUID().toString();

            final int status = mockMvc.perform(get("/api/v1/chat/raids/" + raidId + "/photos")
                            .accept(MediaType.APPLICATION_JSON))
                    .andReturn()
                    .getResponse()
                    .getStatus();

            assertThat(status)
                    .as("비로그인 GET photos 는 기존 permitAll 정책으로 401/403 이 아니어야 한다")
                    .isNotIn(401, 403);
        }
    }

    // ─── Negative (25%) ───────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: 메시지 전송은 비로그인 거부")
    class NegativeCase {

        @Test
        @DisplayName("POST messages — 비로그인 → 401/403 (authenticated 유지)")
        void post_messages_anonymous_is_denied() throws Exception {
            final String raidId = UUID.randomUUID().toString();

            final int status = mockMvc.perform(post("/api/v1/chat/raids/" + raidId + "/messages")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"content\":\"hello\"}"))
                    .andReturn()
                    .getResponse()
                    .getStatus();

            assertThat(status)
                    .as("비로그인 POST 는 SecurityFilterChain 에서 거부되어야 한다")
                    .isIn(401, 403);
        }
    }
}
