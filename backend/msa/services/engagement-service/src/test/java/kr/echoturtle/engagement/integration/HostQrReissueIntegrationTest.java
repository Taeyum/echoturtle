package kr.echoturtle.engagement.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import kr.echoturtle.common.security.UserAuthentication;
import kr.echoturtle.common.security.UserPrincipal;
import kr.echoturtle.engagement.application.HostQrTokenGenerator;
import kr.echoturtle.engagement.application.RaidService;
import kr.echoturtle.engagement.application.dto.HostQrSessionResponse;
import kr.echoturtle.engagement.domain.Raid;
import kr.echoturtle.engagement.domain.RaidStatus;
import kr.echoturtle.engagement.domain.RaidType;
import kr.echoturtle.engagement.infrastructure.persistence.RaidRepository;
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
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.utility.DockerImageName;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 호스트 QR 재발급 endpoint 통합 테스트.
 *
 * <p>{@code POST /api/v1/raids/{raidId}/host-qr/reissue} 의 재발급 시
 * raw 토큰 1회 노출, 이전 hash 무효화(DB 조회 검증),
 * 인증/소유자 검증 negative 시나리오를 Testcontainers PostgreSQL 로 검증한다.</p>
 *
 * <p>{@code GET /api/v1/raids/{raidId}/host-qr} 의 메타 조회도 함께 검증한다.</p>
 *
 * @since 2026-05-17
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Testcontainers
@Tag("integration")
@ActiveProfiles("local")
@DisplayName("HostQrReissue 통합 테스트")
class HostQrReissueIntegrationTest {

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
    MockMvc mockMvc;

    @Autowired
    RaidRepository raidRepository;

    @Autowired
    RaidService raidService;

    @Autowired
    HostQrTokenGenerator hostQrTokenGenerator;

    @Autowired
    ObjectMapper objectMapper;

    private UUID hostId;
    private UUID raidId;

    /**
     * 각 테스트 전 ACTIVE 상태 레이드를 생성한다.
     *
     * <p>테스트 격리를 위해 새 UUID 를 사용하고, activation 을 통해 QR 토큰을 최초 발급한다.</p>
     */
    @BeforeEach
    void setUp() {
        this.hostId = UUID.randomUUID();
        this.raidId = UUID.randomUUID();

        final Raid raid = Raid.builder()
                .id(this.raidId)
                .raidType(RaidType.CITIZEN)
                .creatorId(this.hostId)
                .status(RaidStatus.SCHEDULED)
                .title("QR 재발급 테스트 레이드")
                .capacity(30)
                .scheduledAt(OffsetDateTime.now().minusMinutes(35))
                .endAt(OffsetDateTime.now().plusHours(2))
                .build();
        this.raidRepository.save(raid);

        // 표준 경로로 활성화 (QR 토큰 최초 발급)
        this.raidService.activate(this.raidId, this.hostId);
    }

    // ─── Happy Path ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: POST /api/v1/raids/{raidId}/host-qr/reissue — 정상 재발급")
    class ReissueHappyPath {

        @Test
        @DisplayName("재발급 시 201 Created 와 새 raw 토큰을 반환한다")
        void reissue_returnsNewRawToken() throws Exception {
            final UserPrincipal hostPrincipal = new UserPrincipal(hostId, "USER", "ACTIVE", null);

            mockMvc.perform(post("/api/v1/raids/{raidId}/host-qr/reissue", raidId)
                            .with(authentication(new UserAuthentication(hostPrincipal))))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.qrToken").isNotEmpty())
                    .andExpect(jsonPath("$.hostQrUrl").isNotEmpty())
                    .andExpect(jsonPath("$.expiresAt").isNotEmpty());
        }

        @Test
        @DisplayName("재발급 후 DB 의 active_qr_token_hash 가 갱신된다")
        void reissue_updatesTokenHashInDb() throws Exception {
            // given: 활성화 직후 hash 저장
            final Raid beforeReissue = raidRepository.findById(raidId).orElseThrow();
            final String oldHash = beforeReissue.getActiveQrTokenHash();
            assertThat(oldHash).isNotNull();

            final UserPrincipal hostPrincipal = new UserPrincipal(hostId, "USER", "ACTIVE", null);

            // when: 재발급
            final String responseBody = mockMvc.perform(
                            post("/api/v1/raids/{raidId}/host-qr/reissue", raidId)
                                    .with(authentication(new UserAuthentication(hostPrincipal))))
                    .andExpect(status().isCreated())
                    .andReturn()
                    .getResponse()
                    .getContentAsString();

            final Map<?, ?> responseMap = objectMapper.readValue(responseBody, Map.class);
            final String newRawToken = (String) responseMap.get("qrToken");

            // then: DB hash 갱신 확인
            final Raid afterReissue = raidRepository.findById(raidId).orElseThrow();
            final String newHash = afterReissue.getActiveQrTokenHash();
            assertThat(newHash).isNotEqualTo(oldHash);
            assertThat(newHash).isEqualTo(hostQrTokenGenerator.hashToken(newRawToken));
        }

        @Test
        @DisplayName("재발급 후 이전 hash 로는 검증 불가능하다 (hash 불일치)")
        void reissue_oldHashInvalidated() throws Exception {
            // given: 이전 hash 기록
            final Raid beforeReissue = raidRepository.findById(raidId).orElseThrow();
            final String oldHash = beforeReissue.getActiveQrTokenHash();

            final UserPrincipal hostPrincipal = new UserPrincipal(hostId, "USER", "ACTIVE", null);

            // when: 재발급
            mockMvc.perform(post("/api/v1/raids/{raidId}/host-qr/reissue", raidId)
                            .with(authentication(new UserAuthentication(hostPrincipal))))
                    .andExpect(status().isCreated());

            // then: DB 의 hash 가 old 와 다름 → 이전 hash 무효화 확인
            final Raid afterReissue = raidRepository.findById(raidId).orElseThrow();
            assertThat(afterReissue.getActiveQrTokenHash()).isNotEqualTo(oldHash);
        }
    }

    @Nested
    @DisplayName("Happy: GET /api/v1/raids/{raidId}/host-qr — 메타 조회")
    class MetaHappyPath {

        @Test
        @DisplayName("활성 QR 세션 메타 정보를 반환한다")
        void getHostQrMeta_activeSession_returnsMeta() throws Exception {
            final UserPrincipal hostPrincipal = new UserPrincipal(hostId, "USER", "ACTIVE", null);

            mockMvc.perform(get("/api/v1/raids/{raidId}/host-qr", raidId)
                            .with(authentication(new UserAuthentication(hostPrincipal))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.hostQrUrl").isNotEmpty())
                    .andExpect(jsonPath("$.expiresAt").isNotEmpty());
        }

        @Test
        @DisplayName("메타 응답에 qrToken 은 포함되지 않는다")
        void getHostQrMeta_noRawTokenInResponse() throws Exception {
            final UserPrincipal hostPrincipal = new UserPrincipal(hostId, "USER", "ACTIVE", null);

            mockMvc.perform(get("/api/v1/raids/{raidId}/host-qr", raidId)
                            .with(authentication(new UserAuthentication(hostPrincipal))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.qrToken").doesNotExist());
        }
    }

    // ─── Edge Case ─────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 연속 재발급")
    class EdgeCase {

        @Test
        @DisplayName("연속 재발급 시 매번 다른 raw 토큰을 반환한다")
        void reissue_consecutiveCalls_differentTokens() throws Exception {
            final UserPrincipal hostPrincipal = new UserPrincipal(hostId, "USER", "ACTIVE", null);

            final String body1 = mockMvc.perform(
                            post("/api/v1/raids/{raidId}/host-qr/reissue", raidId)
                                    .with(authentication(new UserAuthentication(hostPrincipal))))
                    .andExpect(status().isCreated())
                    .andReturn().getResponse().getContentAsString();

            final String body2 = mockMvc.perform(
                            post("/api/v1/raids/{raidId}/host-qr/reissue", raidId)
                                    .with(authentication(new UserAuthentication(hostPrincipal))))
                    .andExpect(status().isCreated())
                    .andReturn().getResponse().getContentAsString();

            final Map<?, ?> map1 = objectMapper.readValue(body1, Map.class);
            final Map<?, ?> map2 = objectMapper.readValue(body2, Map.class);
            assertThat(map1.get("qrToken")).isNotEqualTo(map2.get("qrToken"));
        }
    }

    // ─── Negative ──────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: 인증/권한 검증")
    class NegativeCase {

        @Test
        @DisplayName("인증 없이 재발급 요청 시 401 을 반환한다")
        void reissue_withoutAuth_returns401() throws Exception {
            mockMvc.perform(post("/api/v1/raids/{raidId}/host-qr/reissue", raidId))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("다른 사용자가 재발급 요청 시 403 을 반환한다")
        void reissue_differentUser_returns403() throws Exception {
            final UUID otherId = UUID.randomUUID();
            final UserPrincipal otherPrincipal = new UserPrincipal(otherId, "USER", "ACTIVE", null);

            mockMvc.perform(post("/api/v1/raids/{raidId}/host-qr/reissue", raidId)
                            .with(authentication(new UserAuthentication(otherPrincipal))))
                    .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("존재하지 않는 raidId 로 재발급 요청 시 404 를 반환한다")
        void reissue_unknownRaidId_returns404() throws Exception {
            final UUID unknownRaidId = UUID.randomUUID();
            final UserPrincipal hostPrincipal = new UserPrincipal(hostId, "USER", "ACTIVE", null);

            mockMvc.perform(post("/api/v1/raids/{raidId}/host-qr/reissue", unknownRaidId)
                            .with(authentication(new UserAuthentication(hostPrincipal))))
                    .andExpect(status().isNotFound());
        }

        @Test
        @DisplayName("인증 없이 host-qr 메타 조회 시 401 을 반환한다")
        void getHostQrMeta_withoutAuth_returns401() throws Exception {
            mockMvc.perform(get("/api/v1/raids/{raidId}/host-qr", raidId))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("SCHEDULED 레이드 host-qr 재발급 요청 시 409 를 반환한다")
        void reissue_scheduledRaid_returns409() throws Exception {
            final UUID scheduledHostId = UUID.randomUUID();
            final UUID scheduledRaidId = UUID.randomUUID();

            final Raid scheduledRaid = Raid.builder()
                    .id(scheduledRaidId)
                    .raidType(RaidType.CITIZEN)
                    .creatorId(scheduledHostId)
                    .status(RaidStatus.SCHEDULED)
                    .title("예정 레이드")
                    .capacity(30)
                    .scheduledAt(OffsetDateTime.now().plusHours(1))
                    .endAt(OffsetDateTime.now().plusHours(3))
                    .build();
            raidRepository.save(scheduledRaid);

            final UserPrincipal hostPrincipal = new UserPrincipal(scheduledHostId, "USER", "ACTIVE", null);

            mockMvc.perform(post("/api/v1/raids/{raidId}/host-qr/reissue", scheduledRaidId)
                            .with(authentication(new UserAuthentication(hostPrincipal))))
                    .andExpect(status().isConflict());
        }
    }
}
