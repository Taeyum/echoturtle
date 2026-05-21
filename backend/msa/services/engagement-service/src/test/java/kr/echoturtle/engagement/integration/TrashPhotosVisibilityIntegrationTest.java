package kr.echoturtle.engagement.integration;

import kr.echoturtle.common.security.GuestAuthentication;
import kr.echoturtle.common.security.GuestPrincipal;
import kr.echoturtle.common.security.UserAuthentication;
import kr.echoturtle.common.security.UserPrincipal;
import kr.echoturtle.engagement.domain.ActorState;
import kr.echoturtle.engagement.domain.EngagementParticipation;
import kr.echoturtle.engagement.domain.Raid;
import kr.echoturtle.engagement.domain.RaidStatus;
import kr.echoturtle.engagement.domain.RaidType;
import kr.echoturtle.engagement.domain.TrashReportType;
import kr.echoturtle.engagement.infrastructure.persistence.EngagementParticipationRepository;
import kr.echoturtle.engagement.infrastructure.persistence.RaidRepository;
import kr.echoturtle.engagement.record.application.RawPhotoView;
import kr.echoturtle.engagement.record.application.port.RecordTrashPhotoQueryPort;
import kr.echoturtle.engagement.record.application.port.RecordTrashPhotoQueryPort.RecordTrashPhotoPage;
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

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * GET /api/v1/raid-records/official/{raidId}/trash-photos 가시성 매트릭스 통합 테스트.
 *
 * <p>PostgreSQL 16 (Testcontainers) 에 실제 raid + participation 데이터를 적재하고,
 * 5종 가시성 시나리오 + missing trashType 400 negative 를 MockMvc 로 검증한다.</p>
 *
 * <p>{@link RecordTrashPhotoQueryPort} 는 {@link TestPhotoQueryPort} stub 으로 교체하여
 * MongoDB 없이 photo 응답을 제어한다.
 * stub 은 PUBLIC + RAID_ONLY 항목을 각 1 건씩 반환한다.</p>
 *
 * @since 2026-05-14
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Testcontainers
@Tag("integration")
@ActiveProfiles("local")
@DisplayName("TrashPhotos visibility 통합 테스트")
class TrashPhotosVisibilityIntegrationTest {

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

    // ─── Test Photo Port Stub ──────────────────────────────────────────────────

    /**
     * MongoDB 없이 photo 응답을 제어하는 stub port.
     *
     * <p>PUBLIC 항목 1 건 + RAID_ONLY 항목 1 건을 반환한다.
     * 가시성 필터 결과 검증에 사용된다.</p>
     */
    @TestConfiguration
    static class StubPhotoPortConfig {

        static final RawPhotoView PUBLIC_PHOTO = new RawPhotoView(
                "01900000-0000-7000-8000-000000000001",
                "raids/test/photos/public.jpg",
                "image/jpeg",
                "PUBLIC",
                Instant.parse("2026-05-14T10:00:00Z")
        );

        static final RawPhotoView RAID_ONLY_PHOTO = new RawPhotoView(
                "01900000-0000-7000-8000-000000000002",
                "raids/test/photos/raid_only.jpg",
                "image/jpeg",
                "RAID_ONLY",
                Instant.parse("2026-05-14T10:01:00Z")
        );

        @Bean
        @Primary
        RecordTrashPhotoQueryPort testPhotoQueryPort() {
            return new RecordTrashPhotoQueryPort() {
                @Override
                public RecordTrashPhotoPage query(
                        final UUID raidId,
                        final TrashReportType trashType,
                        final String cursor,
                        final int size
                ) {
                    return new RecordTrashPhotoPage(
                            List.of(PUBLIC_PHOTO, RAID_ONLY_PHOTO), null, false);
                }

                @Override
                public long count(final UUID raidId, final TrashReportType trashType) {
                    return 2L;
                }
            };
        }
    }

    // ─── Fixtures ──────────────────────────────────────────────────────────────

    @Autowired
    MockMvc mockMvc;

    @Autowired
    RaidRepository raidRepository;

    @Autowired
    EngagementParticipationRepository participationRepository;

    private UUID raidId;
    private UUID hostId;
    private UUID participantId;
    private UUID outsiderId;

    /**
     * 각 테스트 전 공식 완료 레이드 + 활성 참여자 데이터를 적재한다.
     *
     * <p>테스트 격리를 위해 각 테스트마다 새 UUID 를 사용한다.</p>
     */
    @BeforeEach
    void setUp() {
        this.raidId = UUID.randomUUID();
        this.hostId = UUID.randomUUID();
        this.participantId = UUID.randomUUID();
        this.outsiderId = UUID.randomUUID();

        final Raid raid = Raid.builder()
                .id(this.raidId)
                .raidType(RaidType.OFFICIAL)
                .creatorId(this.hostId)
                .status(RaidStatus.SCHEDULED)
                .title("가시성 테스트 레이드")
                .capacity(30)
                .scheduledAt(OffsetDateTime.now().minusHours(3))
                .endAt(OffsetDateTime.now().minusHours(1))
                .build();
        raid.activate(OffsetDateTime.now().minusHours(3).plusMinutes(1));
        raid.complete(OffsetDateTime.now().minusHours(1));
        this.raidRepository.save(raid);

        final EngagementParticipation participation = EngagementParticipation.builder()
                .id(UUID.randomUUID())
                .raidId(this.raidId)
                .userId(this.participantId)
                .actorStateAtCreation(ActorState.REGISTERED)
                .build();
        this.participationRepository.save(participation);
    }

    // ─── Happy Path ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("HOST — RAID_ONLY 포함 전체 반환")
    class HostVisibility {

        @Test
        @DisplayName("호스트 요청은 PUBLIC + RAID_ONLY 항목 2건을 모두 반환한다")
        void host_returns_fullList_withRaidOnly() throws Exception {
            final UserPrincipal hostPrincipal = new UserPrincipal(
                    hostId, "USER", "ACTIVE", null);

            mockMvc.perform(get("/api/v1/raid-records/official/{raidId}/trash-photos", raidId)
                            .param("trashType", "CIGARETTE")
                            .with(authentication(new UserAuthentication(hostPrincipal))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.raidId").value(raidId.toString()))
                    .andExpect(jsonPath("$.trashType").value("CIGARETTE"))
                    .andExpect(jsonPath("$.photos.length()").value(2))
                    .andExpect(jsonPath("$.hasNext").value(false));
        }
    }

    @Nested
    @DisplayName("PARTICIPANT — RAID_ONLY 포함 전체 반환")
    class ParticipantVisibility {

        @Test
        @DisplayName("활성 참여자 요청은 PUBLIC + RAID_ONLY 항목 2건을 모두 반환한다")
        void participant_returns_fullList_withRaidOnly() throws Exception {
            final UserPrincipal participantPrincipal = new UserPrincipal(
                    participantId, "USER", "ACTIVE", null);

            mockMvc.perform(get("/api/v1/raid-records/official/{raidId}/trash-photos", raidId)
                            .param("trashType", "CIGARETTE")
                            .with(authentication(new UserAuthentication(participantPrincipal))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.photos.length()").value(2));
        }
    }

    @Nested
    @DisplayName("OUTSIDER — RAID_ONLY 항목 제거")
    class OutsiderVisibility {

        @Test
        @DisplayName("비참여 USER 요청은 PUBLIC 항목 1건만 반환하고 RAID_ONLY 는 제거된다")
        void outsider_returns_onlyPublic() throws Exception {
            final UserPrincipal outsiderPrincipal = new UserPrincipal(
                    outsiderId, "USER", "ACTIVE", null);

            mockMvc.perform(get("/api/v1/raid-records/official/{raidId}/trash-photos", raidId)
                            .param("trashType", "CIGARETTE")
                            .with(authentication(new UserAuthentication(outsiderPrincipal))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.photos.length()").value(1))
                    .andExpect(jsonPath("$.photos[0].visibility").value("PUBLIC"));
        }
    }

    @Nested
    @DisplayName("GuestPrincipal — OUTSIDER 동일 처리")
    class GuestPrincipalVisibility {

        @Test
        @DisplayName("GuestPrincipal 요청은 PUBLIC 항목 1건만 반환한다")
        void guest_returns_onlyPublic() throws Exception {
            final GuestPrincipal guestPrincipal = new GuestPrincipal(
                    UUID.randomUUID(), UUID.randomUUID());

            mockMvc.perform(get("/api/v1/raid-records/official/{raidId}/trash-photos", raidId)
                            .param("trashType", "CIGARETTE")
                            .with(authentication(new GuestAuthentication(guestPrincipal))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.photos.length()").value(1))
                    .andExpect(jsonPath("$.photos[0].visibility").value("PUBLIC"));
        }
    }

    @Nested
    @DisplayName("anonymous — 401 응답")
    class AnonymousVisibility {

        @Test
        @DisplayName("인증 정보 없는 요청은 401 을 반환한다")
        void anonymous_returns_401() throws Exception {
            mockMvc.perform(get("/api/v1/raid-records/official/{raidId}/trash-photos", raidId)
                            .param("trashType", "CIGARETTE"))
                    .andExpect(status().isUnauthorized());
        }
    }

    // ─── Edge Case ─────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge — Gateway eng route 매칭 검증")
    class GatewayRouteMatch {

        @Test
        @DisplayName("/api/v1/raid-records/official/{raidId}/trash-photos 경로가 등록되어 있다")
        void path_is_registered() throws Exception {
            final UserPrincipal hostPrincipal = new UserPrincipal(
                    hostId, "USER", "ACTIVE", null);

            mockMvc.perform(get("/api/v1/raid-records/official/{raidId}/trash-photos", raidId)
                            .param("trashType", "CIGARETTE")
                            .with(authentication(new UserAuthentication(hostPrincipal))))
                    .andExpect(status().isOk());
        }
    }

    // ─── Negative ──────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative — 필수 파라미터 누락 + 잘못된 요청")
    class NegativeCase {

        @Test
        @DisplayName("trashType 누락 시 400 + COMMON_003 errorCode 를 반환한다")
        void missingTrashType_returns400_withCommon003() throws Exception {
            final UserPrincipal hostPrincipal = new UserPrincipal(
                    hostId, "USER", "ACTIVE", null);

            mockMvc.perform(get("/api/v1/raid-records/official/{raidId}/trash-photos", raidId)
                            .with(authentication(new UserAuthentication(hostPrincipal))))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("COMMON_003"));
        }

        @Test
        @DisplayName("잘못된 trashType 값 시 400 을 반환한다")
        void invalidTrashType_returns400() throws Exception {
            final UserPrincipal hostPrincipal = new UserPrincipal(
                    hostId, "USER", "ACTIVE", null);

            mockMvc.perform(get("/api/v1/raid-records/official/{raidId}/trash-photos", raidId)
                            .param("trashType", "INVALID_TYPE")
                            .with(authentication(new UserAuthentication(hostPrincipal))))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("존재하지 않는 raidId 로 요청 시 404 + ENG_001 를 반환한다")
        void unknownRaidId_returns404() throws Exception {
            final UserPrincipal hostPrincipal = new UserPrincipal(
                    hostId, "USER", "ACTIVE", null);
            final UUID unknownRaidId = UUID.randomUUID();

            mockMvc.perform(get("/api/v1/raid-records/official/{raidId}/trash-photos", unknownRaidId)
                            .param("trashType", "CIGARETTE")
                            .with(authentication(new UserAuthentication(hostPrincipal))))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("ENG_001"));
        }
    }
}
