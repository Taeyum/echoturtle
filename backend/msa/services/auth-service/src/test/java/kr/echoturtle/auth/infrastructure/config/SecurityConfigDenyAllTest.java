package kr.echoturtle.auth.infrastructure.config;

import kr.echoturtle.auth.infrastructure.kafka.AuthEventPublisher;
import kr.echoturtle.auth.infrastructure.persistence.RefreshTokenStore;
import kr.echoturtle.auth.infrastructure.user.UserServiceClient;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * SecurityConfig denyAll H-5 회귀 테스트.
 *
 * <p>allowlist 에 없는 endpoint 는 403 으로 차단되어야 한다.
 * JPA Auditing 이 메인 앱에 있어 WebMvcTest 슬라이스가 불가하므로 SpringBootTest 로 검증한다.</p>
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration,"
                        + "org.springframework.boot.autoconfigure.data.redis.RedisRepositoriesAutoConfiguration",
                "spring.cloud.discovery.enabled=false",
                "spring.cloud.compatibility-verifier.enabled=false",
                "eureka.client.enabled=false",
                "echoturtle.event.outbox.enabled=false",
                "echoturtle.event.kafka.producer.enabled=false",
                "spring.kafka.bootstrap-servers=localhost:9999",
                "cookie.secure=false",
                "app.security.jwt.issuer=http://auth-service:8080",
                "app.security.jwt.audience=turtle-api",
                "app.security.jwt.kid=test-key",
                "app.security.jwt.access-ttl-seconds=3600",
                "app.security.jwt.refresh-ttl-seconds=1209600"
        }
)
@AutoConfigureMockMvc
@Testcontainers
@ActiveProfiles("test")
@Tag("integration")
class SecurityConfigDenyAllTest {

    @Container
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("turtle_test")
            .withUsername("auth_user")
            .withPassword("test")
            .withInitScript("db/init-test-schema.sql")
            .withReuse(true);

    @MockBean
    RefreshTokenStore refreshTokenStore;
    @MockBean
    AuthEventPublisher authEventPublisher;
    @MockBean
    UserServiceClient userServiceClient;

    @Autowired
    MockMvc mockMvc;

    @DynamicPropertySource
    static void configureProperties(final DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () ->
                postgres.getJdbcUrl() + "?currentSchema=auth&reWriteBatchedInserts=true");
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.jpa.properties.hibernate.default_schema", () -> "auth");
        registry.add("spring.flyway.schemas", () -> "auth");
        registry.add("spring.flyway.default-schema", () -> "auth");
    }

    // ── Happy Path (40%) ─────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy Path: 허용 endpoint 접근")
    class HappyPath {

        @Test
        @DisplayName("/.well-known/jwks.json 은 Spring Security 차단 대상이 아니다 (permitAll)")
        void jwks_isNotBlockedBySecurity() throws Exception {
            mockMvc.perform(get("/.well-known/jwks.json"))
                    .andExpect(result -> {
                        final int status = result.getResponse().getStatus();
                        // 403 이 아니면 Security permitAll 정상 (200/500 모두 허용)
                        org.assertj.core.api.Assertions.assertThat(status).isNotEqualTo(403);
                    });
        }
    }

    // ── Negative Test (30%) ──────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative Test: denyAll — 정의되지 않은 endpoint 차단")
    class NegativeTest {

        @Test
        @DisplayName("H-5: 정의되지 않은 endpoint 는 403 Forbidden 으로 차단된다")
        void undefinedEndpoint_isForbidden() throws Exception {
            mockMvc.perform(get("/api/v1/undefined-endpoint"))
                    .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("H-5: /admin/** 경로는 403 Forbidden 으로 차단된다")
        void adminPath_isForbidden() throws Exception {
            mockMvc.perform(get("/admin/users"))
                    .andExpect(status().isForbidden());
        }
    }
}
