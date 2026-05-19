package kr.echoturtle.engagement.integration;

import kr.echoturtle.common.security.TrustedHeaders;
import kr.echoturtle.engagement.application.ParticipationService;
import kr.echoturtle.engagement.application.RaidService;
import kr.echoturtle.engagement.domain.ActorState;
import kr.echoturtle.engagement.domain.Raid;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.utility.DockerImageName;

import java.time.OffsetDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@code GET /api/v1/users/me/participations} alias endpoint 통합 테스트.
 *
 * <p>monolithic-app 호환 path alias 가 {@code /api/v1/participations/my} 와
 * byte-equal 응답을 반환하는지 Testcontainers PostgreSQL 환경에서 검증한다.</p>
 *
 * <p>user-service 호출은 {@link StubUserLookupPortConfig} stub 으로 대체하여
 * 외부 서비스 없이 독립 실행한다.</p>
 *
 * @since 2026-05-18
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Testcontainers
@Tag("integration")
@ActiveProfiles("local")
@DisplayName("UsersMeParticipations alias 통합 테스트")
class UsersMeParticipationsAliasIntegrationTest {

    // ─── Testcontainers ────────────────────────────────────────────────────────

    @SuppressWarnings("resource")
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>(
            DockerImageName.parse("postgres:16-alpine"))
            .withDatabaseName("turtle")
            .withUsername("engagement_user")
            .withPassword("local")
            .withReuse(true);

    @SuppressWarnings("resource")
    static final KafkaContainer KAFKA = new KafkaContainer(
            DockerImageName.parse("apache/kafka:4.1.2"))
            .withReuse(true);

    static {
        POSTGRES.start();
        KAFKA.start();
    }

    /**
     * Testcontainers 런타임 포트를 Spring 환경에 주입한다.
     *
     * @param registry Spring 동적 프로퍼티 레지스트리
     */
    @DynamicPropertySource
    static void overrideProperties(final DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () ->
                POSTGRES.getJdbcUrl()
                        + "&currentSchema=engagement&reWriteBatchedInserts=true");
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);
        registry.add("spring.flyway.schemas", () -> "engagement");
        registry.add("spring.flyway.default-schema", () -> "engagement");
        registry.add("spring.jpa.properties.hibernate.default_schema", () -> "engagement");
        registry.add("spring.cloud.compatibility-verifier.enabled", () -> "false");
        registry.add("eureka.client.enabled", () -> "false");
        registry.add("echoturtle.common.infra.scheduling.enabled", () -> "false");
        registry.add("echoturtle.event.outbox.fixed-delay", () -> "3600000");
    }

    // ─── Stub Port ─────────────────────────────────────────────────────────────

    /**
     * user-service 없이 닉네임 조회를 대체하는 stub 설정.
     */
    @TestConfiguration
    static class StubUserLookupPortConfig {

        @Bean
        @Primary
        kr.echoturtle.engagement.application.port.UserLookupPort stubUserLookupPort() {
            return userIds -> new kr.echoturtle.engagement.application.port.UserLookupPort.UserLookupResult.UpstreamDown(null);
        }
    }

    // ─── Fixtures ──────────────────────────────────────────────────────────────

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private RaidService raidService;

    @Autowired
    private ParticipationService participationService;

    private static final UUID USER_ID = UUID.randomUUID();
    private static final String USER_ID_STR = USER_ID.toString();

    /**
     * 각 테스트 전 Raid·Participation 픽스처를 초기화한다.
     *
     * <p>각 테스트는 독립적인 UUID 를 사용하므로 별도 teardown 없이 격리된다.</p>
     */
    @BeforeEach
    void setUp() {
        // 각 테스트가 독립 UUID 로 픽스처를 생성하므로 공통 setup 없음.
    }

    // ─── Happy Path ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: 정상 조회")
    class HappyPath {

        @Test
        @DisplayName("GET /users/me/participations — USER 인증 시 200 OK 와 page 응답을 반환한다")
        void listMyParticipations_authenticatedUser_returns200WithPage() throws Exception {
            mockMvc.perform(get("/api/v1/users/me/participations")
                            .param("page", "0")
                            .param("size", "10")
                            .header(TrustedHeaders.X_USER_ID, USER_ID_STR)
                            .header(TrustedHeaders.X_USER_ROLE, "USER")
                            .header(TrustedHeaders.X_ACCOUNT_STATE, "REGISTERED"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content").isArray())
                    .andExpect(jsonPath("$.totalElements").isNumber());
        }

        @Test
        @DisplayName("GET /users/me/participations — 참여 1건 후 content.length()=1 반환")
        void listMyParticipations_withOneParticipation_returns1() throws Exception {
            final UUID userId = UUID.randomUUID();
            final OffsetDateTime scheduledAt = OffsetDateTime.now().minusMinutes(35);
            final OffsetDateTime endAt = scheduledAt.plusHours(2);

            final Raid raid = raidService.createCitizenRaid(
                    UUID.randomUUID(), "alias 참여 테스트 레이드", null, null,
                    null, null, 10, scheduledAt, endAt);
            participationService.apply(raid.getId(), userId, ActorState.REGISTERED);

            mockMvc.perform(get("/api/v1/users/me/participations")
                            .param("page", "0")
                            .param("size", "20")
                            .header(TrustedHeaders.X_USER_ID, userId.toString())
                            .header(TrustedHeaders.X_USER_ROLE, "USER")
                            .header(TrustedHeaders.X_ACCOUNT_STATE, "REGISTERED"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content.length()").value(1))
                    .andExpect(jsonPath("$.content[0].id").exists())
                    .andExpect(jsonPath("$.content[0].raidId").value(raid.getId().toString()))
                    .andExpect(jsonPath("$.content[0].userId").value(userId.toString()))
                    .andExpect(jsonPath("$.content[0].raid.raidId").value(raid.getId().toString()))
                    .andExpect(jsonPath("$.content[0].raid.title").value("alias 참여 테스트 레이드"))
                    .andExpect(jsonPath("$.content[0].raid.status").value("SCHEDULED"))
                    .andExpect(jsonPath("$.content[0].raid.type").value("CITIZEN"))
                    .andExpect(jsonPath("$.content[0].description").exists())
                    .andExpect(jsonPath("$.totalElements").value(1));
        }

        @Test
        @DisplayName("/users/me/participations 와 /participations/my 의 응답 body 가 byte-equal 하다")
        void aliasBytesEqualOriginal() throws Exception {
            final UUID userId = UUID.randomUUID();
            final OffsetDateTime scheduledAt = OffsetDateTime.now().minusMinutes(35);
            final OffsetDateTime endAt = scheduledAt.plusHours(2);

            final Raid raid = raidService.createCitizenRaid(
                    UUID.randomUUID(), "byte-equal 검증 레이드", null, null,
                    null, null, 5, scheduledAt, endAt);
            participationService.apply(raid.getId(), userId, ActorState.REGISTERED);

            final MvcResult aliasResult = mockMvc.perform(
                            get("/api/v1/users/me/participations")
                                    .param("page", "0").param("size", "20")
                                    .header(TrustedHeaders.X_USER_ID, userId.toString())
                                    .header(TrustedHeaders.X_USER_ROLE, "USER")
                                    .header(TrustedHeaders.X_ACCOUNT_STATE, "REGISTERED"))
                    .andExpect(status().isOk())
                    .andReturn();

            final MvcResult originalResult = mockMvc.perform(
                            get("/api/v1/participations/my")
                                    .param("page", "0").param("size", "20")
                                    .header(TrustedHeaders.X_USER_ID, userId.toString())
                                    .header(TrustedHeaders.X_USER_ROLE, "USER")
                                    .header(TrustedHeaders.X_ACCOUNT_STATE, "REGISTERED"))
                    .andExpect(status().isOk())
                    .andReturn();

            final String aliasBody = aliasResult.getResponse().getContentAsString();
            final String originalBody = originalResult.getResponse().getContentAsString();

            assertThat(aliasBody).isEqualTo(originalBody);
        }
    }

    // ─── Edge Case ─────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 경계값 조회")
    class EdgeCase {

        @Test
        @DisplayName("GET /users/me/participations — 참여 이력이 0건이면 빈 content 를 반환한다")
        void listMyParticipations_noParticipation_returnsEmptyPage() throws Exception {
            final UUID userId = UUID.randomUUID();

            mockMvc.perform(get("/api/v1/users/me/participations")
                            .param("page", "0")
                            .param("size", "20")
                            .header(TrustedHeaders.X_USER_ID, userId.toString())
                            .header(TrustedHeaders.X_USER_ROLE, "USER")
                            .header(TrustedHeaders.X_ACCOUNT_STATE, "REGISTERED"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content").isEmpty())
                    .andExpect(jsonPath("$.totalElements").value(0));
        }
    }

    // ─── Negative ──────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: 오류 시나리오")
    class NegativeCase {

        @Test
        @DisplayName("GET /users/me/participations — 미인증 요청 시 401 을 반환한다")
        void listMyParticipations_unauthenticated_returns401() throws Exception {
            // SecurityConfig 의 HttpStatusEntryPoint(UNAUTHORIZED) 설정에 의해
            // 인증 객체가 없는 요청은 401 Unauthorized 를 반환한다.
            mockMvc.perform(get("/api/v1/users/me/participations"))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("GET /users/me/participations — GUEST 인증 시 403 을 반환한다")
        void listMyParticipations_guestAuth_returns403() throws Exception {
            mockMvc.perform(get("/api/v1/users/me/participations")
                            .header(TrustedHeaders.X_GUEST_ID, UUID.randomUUID().toString()))
                    .andExpect(status().isForbidden());
        }
    }
}
