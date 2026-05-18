package kr.echoturtle.engagement.security;

import com.redis.testcontainers.RedisContainer;
import kr.echoturtle.engagement.config.SecurityConfig;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.utility.DockerImageName;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * engagement-service 공개 raid GET endpoint 의 anonymous 접근 허용을 검증하는 통합 테스트.
 *
 * <p>실제 {@link SecurityConfig} 를 로드하여 monolithic-app parity 가 유지되는지
 * 회귀 방지 목적으로 검증한다. 모든 시나리오는 인증 헤더 없는 anonymous 요청을 사용하며,
 * 200 또는 404/4xx ProblemDetail 응답은 허용하되 401/403 은 절대 허용하지 않는다.</p>
 *
 * <p>Testcontainers PostgreSQL 16-alpine + Apache Kafka 4.1.2 + Redis 7-alpine 컨테이너를
 * 정적으로 공유하여 사용한다.
 * OutboxPublisher 빈이 KafkaTemplate + outbox.enabled 조건에 의해 등록되므로
 * KafkaContainer 와 outbox 활성화 설정이 모두 필요하다. Kafka consumer 는
 * {@code autoStartup=false} 로 실제 메시지 소비는 수행하지 않는다.
 * Redis 는 SSE ticket 저장소 빈 등록에 필요하다.</p>
 *
 * @since 2026-05-18
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Testcontainers
@Tag("integration")
@ActiveProfiles("local")
@DisplayName("EngagementService 공개 raid endpoint 인증 허용 통합 테스트")
class EngagementSecurityConfigPermitAllIntegrationTest {

    @Container
    @SuppressWarnings("resource")
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>(
            DockerImageName.parse("postgres:16-alpine"))
            .withDatabaseName("turtle")
            .withUsername("engagement_user")
            .withPassword("local")
            .withReuse(true);

    @Container
    @SuppressWarnings("resource")
    static final KafkaContainer KAFKA = new KafkaContainer(
            DockerImageName.parse("apache/kafka:4.1.2"))
            .withReuse(true);

    @Container
    @SuppressWarnings("resource")
    static final RedisContainer REDIS = new RedisContainer(
            DockerImageName.parse("redis:7-alpine"))
            .withReuse(true);

    @DynamicPropertySource
    static void overrideProperties(final DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () ->
                POSTGRES.getJdbcUrl() + "&currentSchema=engagement&reWriteBatchedInserts=true");
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.flyway.schemas", () -> "engagement");
        registry.add("spring.flyway.default-schema", () -> "engagement");
        registry.add("spring.jpa.properties.hibernate.default_schema", () -> "engagement");
        registry.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379).toString());
        registry.add("spring.cloud.compatibility-verifier.enabled", () -> "false");
        registry.add("eureka.client.enabled", () -> "false");
        // OutboxPublisher 빈 등록을 위해 kafka.producer + outbox 모두 활성화 필요
        // (EngagementEventPublisher 가 OutboxPublisher 를 직접 주입받음)
        registry.add("echoturtle.event.kafka.producer.enabled", () -> "true");
        registry.add("echoturtle.event.outbox.enabled", () -> "true");
        // consumer autoStartup=false 이므로 실제 메시지 소비는 안 함
        registry.add("echoturtle.event.kafka.consumer.enabled", () -> "false");
        // ShedLock 스케줄링 비활성화 — 테스트 격리
        registry.add("echoturtle.common.infra.scheduling.enabled", () -> "false");
        // Outbox Relay 백그라운드 실행 정지 (1시간 주기)
        registry.add("echoturtle.event.outbox.fixed-delay", () -> "3600000");
    }

    @Autowired
    private MockMvc mockMvc;

    // ─── Happy: 공개 목록 endpoint ───────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: 공개 raid 목록 anonymous GET — 401/403 아님")
    class PublicRaidListEndpoints {

        @Test
        @DisplayName("GET /api/v1/raids/official — anonymous 접근 시 401/403 반환 안 함")
        void getOfficialRaids_anonymous_notUnauthorized() throws Exception {
            mockMvc.perform(get("/api/v1/raids/official"))
                    .andExpect(status().is(not401or403()));
        }

        @Test
        @DisplayName("GET /api/v1/raids/citizen — anonymous 접근 시 401/403 반환 안 함")
        void getCitizenRaids_anonymous_notUnauthorized() throws Exception {
            mockMvc.perform(get("/api/v1/raids/citizen"))
                    .andExpect(status().is(not401or403()));
        }

        @Test
        @DisplayName("GET /api/v1/raids/citizen/location-stats — anonymous 접근 시 401/403 반환 안 함")
        void getCitizenLocationStats_anonymous_notUnauthorized() throws Exception {
            mockMvc.perform(get("/api/v1/raids/citizen/location-stats"))
                    .andExpect(status().is(not401or403()));
        }

        @Test
        @DisplayName("GET /api/v1/raids/citizen/explore — anonymous 접근 시 401/403 반환 안 함")
        void getCitizenExplore_anonymous_notUnauthorized() throws Exception {
            mockMvc.perform(get("/api/v1/raids/citizen/explore"))
                    .andExpect(status().is(not401or403()));
        }
    }

    // ─── Happy: UUID RegexRequestMatcher ────────────────────────────────────────

    @Nested
    @DisplayName("Happy: 레이드 단건 UUID RegexRequestMatcher — 401/403 아님")
    class RaidByIdUuidMatcher {

        @Test
        @DisplayName("GET /api/v1/raids/{raidId} UUID 형식 — anonymous 접근 시 401/403 반환 안 함")
        void getRaidById_validUuid_anonymous_notUnauthorized() throws Exception {
            final String raidId = "00000000-0000-0000-0000-000000000001";
            mockMvc.perform(get("/api/v1/raids/{raidId}", raidId))
                    .andExpect(status().is(not401or403()));
        }
    }

    // ─── Happy: SSE trash-stream permitAll (ticket 기반) ─────────────────────────

    @Nested
    @DisplayName("Happy: SSE trash-stream anonymous GET — Security 401 반환 안 함")
    class SseTrashStreamPermitAll {

        @Test
        @DisplayName("GET /api/v1/raids/{raidId}/trash-stream — query string 없이 anonymous 접근 시 Security 401 반환 안 함")
        void getTrashStream_anonymous_noTicket_notUnauthorized() throws Exception {
            final String raidId = "00000000-0000-0000-0000-000000000001";
            mockMvc.perform(get("/api/v1/raids/{raidId}/trash-stream", raidId))
                    .andExpect(status().is(Matchers.not(Matchers.is(401))));
        }

        @Test
        @DisplayName("GET /api/v1/raids/{raidId}/trash-stream?ticket=dummy — 유효하지 않은 ticket 이면 Security 401 이 아닌 응용 계층 오류(400/403)를 반환한다")
        void getTrashStream_anonymous_invalidTicket_notSecurityUnauthorized() throws Exception {
            // 유효하지 않은 ticket → SecurityConfig permitAll 통과 후 Controller 에서 BusinessException(FORBIDDEN) 반환
            // 401 은 Security 계층 미인증 응답이므로 반환 안 함이 보장되어야 한다
            final String raidId = "00000000-0000-0000-0000-000000000002";
            mockMvc.perform(get("/api/v1/raids/" + raidId + "/trash-stream?ticket=dummy-ticket")
                    .header("Accept", "text/event-stream"))
                    .andExpect(status().is(Matchers.not(Matchers.is(401))));
        }
    }

    // ─── Negative: SSE ticket 발급 endpoint 인증 필수 ────────────────────────────

    @Nested
    @DisplayName("Negative: SSE ticket 발급 POST — anonymous 접근 시 401 반환")
    class SseTicketAuthRequired {

        @Test
        @DisplayName("POST /api/v1/sse/tickets — anonymous 접근 시 401 반환 (인증 필수)")
        void postSseTickets_anonymous_returns401() throws Exception {
            mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                    .post("/api/v1/sse/tickets")
                    .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                    .content("{\"raidId\":\"00000000-0000-0000-0000-000000000001\"}"))
                    .andExpect(status().isUnauthorized());
        }
    }

    // ─── Negative: 인증 필수 endpoint 회귀 확인 ──────────────────────────────────

    @Nested
    @DisplayName("Negative: 인증 필수 endpoint 는 anonymous 호출 시 인증/권한 오류 반환")
    class AuthRequiredEndpoints {

        @Test
        @DisplayName("GET /api/v1/raids/me — anonymous 접근 시 401 또는 403 반환 (인증 필수)")
        void getMyRaids_anonymous_returns4xx() throws Exception {
            // engagement-service 에 authenticationEntryPoint 미설정 시 403 반환
            // 401/403 모두 permitAll 미적용 endpoint 의 올바른 응답이다
            mockMvc.perform(get("/api/v1/raids/me"))
                    .andExpect(status().is(
                            org.hamcrest.Matchers.anyOf(
                                    org.hamcrest.Matchers.is(401),
                                    org.hamcrest.Matchers.is(403)
                            )
                    ));
        }
    }

    /**
     * 401/403 이 아닌 상태코드 Matcher 를 반환한다.
     *
     * <p>SecurityConfig permitAll 에 의해 anonymous 요청이 통과되면 200/404/400 등을 반환하며,
     * 401/403 이 반환되면 permitAll 설정 누락으로 판단한다.</p>
     *
     * @return 401/403 이 아닌 상태코드에 대한 Hamcrest Matcher
     */
    private static org.hamcrest.Matcher<Integer> not401or403() {
        return Matchers.not(
                Matchers.anyOf(
                        Matchers.is(401),
                        Matchers.is(403)
                )
        );
    }
}
