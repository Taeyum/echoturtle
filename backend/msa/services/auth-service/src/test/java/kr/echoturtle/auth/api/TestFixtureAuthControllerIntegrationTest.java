package kr.echoturtle.auth.api;

import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import jakarta.servlet.http.Cookie;
import kr.echoturtle.auth.infrastructure.kafka.AuthEventPublisher;
import kr.echoturtle.auth.infrastructure.persistence.RefreshTokenStore;
import kr.echoturtle.auth.infrastructure.user.UserServiceClient;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.NoSuchBeanDefinitionException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.ApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * TestFixtureAuthController local on/off + profile audit 통합 테스트.
 *
 * <p>local profile + flag=true 시 fixture login 200 + AUTH_SESSION 쿠키 발급 + JWT decode 검증.
 * flag=false (test profile) 시 빈 미생성을 확인한다.</p>
 *
 * @since 2026-05-14
 */
class TestFixtureAuthControllerIntegrationTest {

    // ── Happy Path: local profile + flag=true ────────────────────────────────

    /**
     * local 프로파일 + auth.test-fixture.enabled=true — 컨트롤러 활성 + 정상 응답 검증.
     */
    @Nested
    @DisplayName("Happy Path: local profile + flag=true — 200 + AUTH_SESSION 쿠키 + JWT 검증")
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
                    "app.security.jwt.refresh-ttl-seconds=1209600",
                    "auth.test-fixture.enabled=true"
            }
    )
    @AutoConfigureMockMvc
    @Testcontainers
    @ActiveProfiles("local")
    @Tag("integration")
    class LocalOnTest {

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

        @Autowired
        ApplicationContext applicationContext;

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

        @Test
        @DisplayName("fixture login 요청 시 200 OK 와 userId/role/accessToken 을 반환한다")
        void fixtureLogin_returns200WithBody() throws Exception {
            this.mockMvc.perform(post("/internal/test-fixture/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"userId\":\"550e8400-e29b-41d4-a716-446655440000\",\"role\":\"HOST\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.userId").value("550e8400-e29b-41d4-a716-446655440000"))
                    .andExpect(jsonPath("$.role").value("HOST"))
                    .andExpect(jsonPath("$.accessToken").isNotEmpty());
        }

        @Test
        @DisplayName("fixture login 응답에 AUTH_SESSION HttpOnly 쿠키가 부착된다")
        void fixtureLogin_setsAuthSessionCookie() throws Exception {
            final MvcResult result = this.mockMvc.perform(post("/internal/test-fixture/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"userId\":\"550e8400-e29b-41d4-a716-446655440001\",\"role\":\"PARTICIPANT\"}"))
                    .andExpect(status().isOk())
                    .andReturn();

            final Cookie authCookie = result.getResponse().getCookie("AUTH_SESSION");
            assertThat(authCookie).isNotNull();
            assertThat(authCookie.isHttpOnly()).isTrue();
            assertThat(authCookie.getValue()).isNotBlank();
        }

        @Test
        @DisplayName("fixture login 발급 JWT 를 decode 하면 role 클레임이 Spring Security 매핑 후 값과 일치한다")
        void fixtureLogin_jwtContainsSecurityMappedRoleClaim() throws Exception {
            final MvcResult result = this.mockMvc.perform(post("/internal/test-fixture/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"userId\":\"550e8400-e29b-41d4-a716-446655440002\",\"role\":\"OUTSIDER\"}"))
                    .andExpect(status().isOk())
                    .andReturn();

            final Cookie authCookie = result.getResponse().getCookie("AUTH_SESSION");
            assertThat(authCookie).isNotNull();

            final JWTClaimsSet claims = SignedJWT.parse(authCookie.getValue()).getJWTClaimsSet();
            // .http 시나리오의 raid 참여 시점 역할 (OUTSIDER) → Spring Security role (USER) 로
            // TestFixtureLoginUseCase#toSecurityRole 가 매핑한다. JWT 에는 매핑된 USER 가 들어간다.
            assertThat(claims.getClaim("role")).isEqualTo("USER");
            assertThat(claims.getSubject()).isEqualTo("550e8400-e29b-41d4-a716-446655440002");
        }

        @Test
        @DisplayName("TestFixtureAuthController 빈이 ApplicationContext 에 등록된다")
        void testFixtureController_beanIsRegistered() {
            assertThat(this.applicationContext.getBean(TestFixtureAuthController.class)).isNotNull();
        }
    }

    // ── Negative Test: test profile (flag 미설정) — 빈 미생성 ─────────────────

    /**
     * test 프로파일 (기본) — @Profile("local") 불일치로 컨트롤러 빈 미생성 검증.
     */
    @Nested
    @DisplayName("Negative Test: test profile — @Profile(local) 불일치로 빈 미생성")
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
    class TestProfileAuditTest {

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

        @Autowired
        ApplicationContext applicationContext;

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

        @Test
        @DisplayName("test profile 에서 TestFixtureAuthController 빈은 등록되지 않는다")
        void testProfile_testFixtureController_beanNotPresent() {
            assertThatThrownBy(() ->
                    this.applicationContext.getBean(TestFixtureAuthController.class)
            ).isInstanceOf(NoSuchBeanDefinitionException.class);
        }

        @Test
        @DisplayName("test profile 에서 /internal/test-fixture/auth/login 는 404 를 반환한다")
        void testProfile_fixtureLoginEndpoint_returns404() throws Exception {
            this.mockMvc.perform(post("/internal/test-fixture/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"userId\":\"550e8400-e29b-41d4-a716-446655440099\",\"role\":\"HOST\"}"))
                    .andExpect(status().isNotFound());
        }
    }

    // ── Negative Test: local profile + flag=false — 빈 미생성 ────────────────

    /**
     * local 프로파일 + auth.test-fixture.enabled=false — @ConditionalOnProperty 불충족으로 빈 미생성.
     */
    @Nested
    @DisplayName("Negative Test: local profile + flag=false — ConditionalOnProperty 불충족으로 빈 미생성")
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
                    "app.security.jwt.refresh-ttl-seconds=1209600",
                    "auth.test-fixture.enabled=false"
            }
    )
    @AutoConfigureMockMvc
    @Testcontainers
    @ActiveProfiles("local")
    @Tag("integration")
    class LocalFlagOffTest {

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

        @Autowired
        ApplicationContext applicationContext;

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

        @Test
        @DisplayName("auth.test-fixture.enabled=false 이면 TestFixtureAuthController 빈이 미등록된다")
        void flagFalse_testFixtureController_beanNotPresent() {
            assertThatThrownBy(() ->
                    this.applicationContext.getBean(TestFixtureAuthController.class)
            ).isInstanceOf(NoSuchBeanDefinitionException.class);
        }

        @Test
        @DisplayName("auth.test-fixture.enabled=false 이면 /internal/test-fixture/auth/login 는 404 를 반환한다")
        void flagFalse_fixtureLoginEndpoint_returns404() throws Exception {
            this.mockMvc.perform(post("/internal/test-fixture/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"userId\":\"550e8400-e29b-41d4-a716-446655440098\",\"role\":\"HOST\"}"))
                    .andExpect(status().isNotFound());
        }
    }
}
