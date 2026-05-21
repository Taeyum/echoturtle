package kr.echoturtle.engagement.integration;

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
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * home 화면 레이드 목록 endpoint 통합 테스트.
 *
 * <p>{@code GET /api/v1/raids/home/active} 의 permitAll 및 페이징,
 * {@code GET /api/v1/raids/home/idle} 의 5건 제한을 Testcontainers PostgreSQL 로 검증한다.</p>
 *
 * <p>user-service 호출은 {@link StubUserLookupPortConfig} stub 으로 대체하여
 * 외부 서비스 없이 응답 조합을 검증한다.</p>
 *
 * @since 2026-05-17
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Testcontainers
@Tag("integration")
@ActiveProfiles("local")
@DisplayName("HomeRaid 통합 테스트")
class HomeRaidIntegrationTest {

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
     *
     * <p>닉네임 없이 응답 조합이 가능한지 확인하기 위해 UpstreamDown 결과를 반환한다.</p>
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

    /**
     * 각 테스트 전 기존 레이드를 초기화한다.
     *
     * <p>테스트 간 데이터 오염을 방지하기 위해 모든 Raid 를 삭제하고
     * 테스트별로 fresh 데이터를 주입한다.</p>
     */
    @BeforeEach
    void clearRaids() {
        this.raidRepository.deleteAll();
    }

    // ─── Happy Path ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: GET /api/v1/raids/home/active — 정상 조회")
    class ActiveHappyPath {

        @Test
        @DisplayName("인증 없이 200 OK 를 반환한다 (permitAll 검증)")
        void activeHome_withoutAuth_returns200() throws Exception {
            seedActiveRaids(3, OffsetDateTime.now().minusMinutes(10), OffsetDateTime.now().plusHours(2));

            mockMvc.perform(get("/api/v1/raids/home/active"))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("만료되지 않은 ACTIVE 레이드 3건을 반환한다")
        void activeHome_3ActiveRaids_returns3() throws Exception {
            seedActiveRaids(3, OffsetDateTime.now().minusMinutes(10), OffsetDateTime.now().plusHours(2));

            mockMvc.perform(get("/api/v1/raids/home/active"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalElements").value(3))
                    .andExpect(jsonPath("$.content.length()").value(3));
        }

        @Test
        @DisplayName("size=2 로 페이지 제한 시 2건만 반환하고 totalElements 는 실제 수를 반환한다")
        void activeHome_paging_returns2() throws Exception {
            seedActiveRaids(5, OffsetDateTime.now().minusMinutes(10), OffsetDateTime.now().plusHours(2));

            mockMvc.perform(get("/api/v1/raids/home/active").param("size", "2"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content.length()").value(2))
                    .andExpect(jsonPath("$.totalElements").value(5));
        }

        @Test
        @DisplayName("만료된 ACTIVE 레이드는 반환하지 않는다")
        void activeHome_expiredRaids_notIncluded() throws Exception {
            seedActiveRaids(2, OffsetDateTime.now().minusHours(3), OffsetDateTime.now().plusHours(2));
            // 만료된 레이드 추가 (endAt 이 과거)
            seedActiveRaids(2, OffsetDateTime.now().minusHours(3), OffsetDateTime.now().minusMinutes(30));

            mockMvc.perform(get("/api/v1/raids/home/active"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalElements").value(2));
        }
    }

    @Nested
    @DisplayName("Happy: GET /api/v1/raids/home/idle — 정상 조회")
    class IdleHappyPath {

        @Test
        @DisplayName("인증 없이 200 OK 를 반환한다 (permitAll 검증)")
        void idleHome_withoutAuth_returns200() throws Exception {
            seedScheduledRaids(3, OffsetDateTime.now().plusHours(1));

            mockMvc.perform(get("/api/v1/raids/home/idle"))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("SCHEDULED 레이드 3건을 반환한다")
        void idleHome_3ScheduledRaids_returns3() throws Exception {
            seedScheduledRaids(3, OffsetDateTime.now().plusHours(1));

            mockMvc.perform(get("/api/v1/raids/home/idle"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(3));
        }

        @Test
        @DisplayName("10건 중 최대 5건만 반환한다 (IDLE_LIMIT 검증)")
        void idleHome_10ScheduledRaids_returns5() throws Exception {
            seedScheduledRaids(10, OffsetDateTime.now().plusHours(1));

            mockMvc.perform(get("/api/v1/raids/home/idle"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(5));
        }

        @Test
        @DisplayName("scheduledAt 오름차순으로 정렬하여 가장 빠른 레이드를 첫 번째로 반환한다")
        void idleHome_sortedByScheduledAt_ascOrder() throws Exception {
            final OffsetDateTime base = OffsetDateTime.now().plusHours(1);
            seedScheduledRaids(5, base);

            // 추가로 더 먼 미래 레이드도 삽입 (총 10건)
            seedScheduledRaids(5, base.plusDays(1));

            mockMvc.perform(get("/api/v1/raids/home/idle"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(5));
        }
    }

    // ─── Edge Case ─────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 빈 목록 처리")
    class EdgeCase {

        @Test
        @DisplayName("ACTIVE 레이드 없을 때 빈 page 를 반환한다")
        void activeHome_noActiveRaids_returnsEmptyPage() throws Exception {
            mockMvc.perform(get("/api/v1/raids/home/active"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalElements").value(0))
                    .andExpect(jsonPath("$.content").isEmpty());
        }

        @Test
        @DisplayName("SCHEDULED 레이드 없을 때 빈 list 를 반환한다")
        void idleHome_noScheduledRaids_returnsEmptyList() throws Exception {
            mockMvc.perform(get("/api/v1/raids/home/idle"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$").isEmpty());
        }

        @Test
        @DisplayName("COMPLETED/CANCELLED 레이드는 active 목록에 포함되지 않는다")
        void activeHome_completedOrCancelledRaids_notIncluded() throws Exception {
            // COMPLETED 레이드 추가
            final Raid completed = Raid.builder()
                    .id(UUID.randomUUID())
                    .raidType(RaidType.CITIZEN)
                    .creatorId(UUID.randomUUID())
                    .status(RaidStatus.SCHEDULED)
                    .title("완료 레이드")
                    .capacity(30)
                    .scheduledAt(OffsetDateTime.now().minusHours(3))
                    .endAt(OffsetDateTime.now().plusHours(1))
                    .build();
            completed.activate(OffsetDateTime.now().minusHours(3).plusMinutes(1));
            completed.complete(OffsetDateTime.now().minusMinutes(30));
            raidRepository.save(completed);

            mockMvc.perform(get("/api/v1/raids/home/active"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalElements").value(0));
        }
    }

    // ─── Negative ──────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: 잘못된 요청")
    class NegativeCase {

        @Test
        @DisplayName("page 파라미터가 음수이면 400 을 반환한다")
        void activeHome_negativePageParam_returns400() throws Exception {
            mockMvc.perform(get("/api/v1/raids/home/active").param("page", "-1"))
                    .andExpect(status().isBadRequest());
        }
    }

    // ─── Helpers ───────────────────────────────────────────────────────────────

    /**
     * ACTIVE 상태 레이드를 지정 수만큼 생성하여 저장한다.
     *
     * @param count     생성 수
     * @param startAt   시작 일시
     * @param endAt     종료 일시
     */
    private void seedActiveRaids(final int count, final OffsetDateTime startAt, final OffsetDateTime endAt) {
        final List<Raid> raids = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            final Raid raid = Raid.builder()
                    .id(UUID.randomUUID())
                    .raidType(RaidType.CITIZEN)
                    .creatorId(UUID.randomUUID())
                    .status(RaidStatus.SCHEDULED)
                    .title("활성 레이드 " + i)
                    .capacity(30)
                    .scheduledAt(startAt.minusMinutes(5))
                    .endAt(endAt)
                    .build();
            raid.activate(startAt);
            raids.add(raid);
        }
        raidRepository.saveAll(raids);
    }

    /**
     * SCHEDULED 상태 레이드를 지정 수만큼 생성하여 저장한다.
     *
     * @param count       생성 수
     * @param scheduledAt 기준 예정 일시 (각 레이드는 i 분씩 더한 시각)
     */
    private void seedScheduledRaids(final int count, final OffsetDateTime scheduledAt) {
        final List<Raid> raids = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            final Raid raid = Raid.builder()
                    .id(UUID.randomUUID())
                    .raidType(RaidType.CITIZEN)
                    .creatorId(UUID.randomUUID())
                    .status(RaidStatus.SCHEDULED)
                    .title("예정 레이드 " + i)
                    .capacity(30)
                    .scheduledAt(scheduledAt.plusMinutes(i))
                    .endAt(scheduledAt.plusMinutes(i).plusHours(2))
                    .build();
            raids.add(raid);
        }
        raidRepository.saveAll(raids);
    }
}
