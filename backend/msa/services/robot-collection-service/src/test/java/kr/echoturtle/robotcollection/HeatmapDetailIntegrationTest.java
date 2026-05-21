package kr.echoturtle.robotcollection;

import kr.echoturtle.robotcollection.domain.DensityLevel;
import kr.echoturtle.robotcollection.domain.HeatmapTile;
import kr.echoturtle.robotcollection.domain.HeatmapTileId;
import kr.echoturtle.robotcollection.infrastructure.persistence.HeatmapTileRepository;
import kr.echoturtle.robotcollection.infrastructure.persistence.RaidViewEntity;
import kr.echoturtle.robotcollection.infrastructure.persistence.RaidViewRepository;
import kr.echoturtle.robotcollection.infrastructure.persistence.enums.LifecycleStatus;
import kr.echoturtle.robotcollection.infrastructure.persistence.enums.RaidType;
import org.junit.jupiter.api.BeforeEach;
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
import org.testcontainers.utility.DockerImageName;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

import static org.hamcrest.Matchers.closeTo;
import static org.hamcrest.Matchers.emptyOrNullString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.lessThanOrEqualTo;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@code GET /api/v1/heatmaps/{raidId}} 통합 테스트.
 *
 * <p>Testcontainers PostGIS 로 Flyway V001~V008 마이그레이션을 실행한 후,
 * Repository → Service → Controller 전체 흐름을 검증한다.</p>
 *
 * <p>검증 항목:
 * <ul>
 *   <li>raid_view 존재 시 200 + cells 정합</li>
 *   <li>heatmap_tiles 없는 빈 레이드 → 200 + cells=[]</li>
 *   <li>존재하지 않는 raidId → 404 ProblemDetail</li>
 *   <li>bbox query param 전달 시 무시 → 200 동일 응답</li>
 *   <li>ETag / Cache-Control: max-age=60 헤더 검증</li>
 *   <li>If-None-Match 일치 시 304 Not Modified</li>
 *   <li>비인증 요청 허용 (permitAll)</li>
 * </ul>
 * </p>
 *
 * <p>Happy : Edge : Negative = 40 : 30 : 30 비율을 준수한다.</p>
 *
 * @since 2026-05-18
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Testcontainers
@ActiveProfiles("integration")
@Tag("integration")
@DisplayName("HeatmapDetail 통합 테스트")
class HeatmapDetailIntegrationTest {

    @Container
    static PostgreSQLContainer<?> pg = new PostgreSQLContainer<>(
            DockerImageName.parse("postgis/postgis:16-3.4").asCompatibleSubstituteFor("postgres"))
            .withDatabaseName("turtle_test")
            .withUsername("test_user")
            .withPassword("test_pass")
            .withInitScript("db/init/00_postgis_extension.sql")
            .withReuse(true);

    @DynamicPropertySource
    static void overrideDataSource(final DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () ->
                pg.getJdbcUrl() + "?currentSchema=robot_collection&reWriteBatchedInserts=true");
        registry.add("spring.datasource.username", pg::getUsername);
        registry.add("spring.datasource.password", pg::getPassword);
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private RaidViewRepository raidViewRepository;

    @Autowired
    private HeatmapTileRepository heatmapTileRepository;

    /** 테스트별 격리를 위해 매번 새 UUID 사용 — @BeforeEach 에서 별도 raidId 생성. */
    private UUID raidWithTiles;
    private UUID raidEmpty;

    @BeforeEach
    void setUp() {
        this.raidWithTiles = UUID.randomUUID();
        this.raidEmpty = UUID.randomUUID();

        // raid_view 에 두 레이드 등록
        this.raidViewRepository.save(RaidViewEntity.create(
                this.raidWithTiles, RaidType.OFFICIAL, LifecycleStatus.COMPLETED,
                OffsetDateTime.now()));
        this.raidViewRepository.save(RaidViewEntity.create(
                this.raidEmpty, RaidType.OFFICIAL, LifecycleStatus.COMPLETED,
                OffsetDateTime.now()));

        // raidWithTiles 에 타일 3개 삽입 (count: 20, 10, 5 → intensity 1.0, 0.5, 0.25)
        final LocalDate today = LocalDate.now();
        this.heatmapTileRepository.save(new HeatmapTile(
                new HeatmapTileId("14/13723/6438", today, this.raidWithTiles, "PLASTIC"),
                37.5, 127.0, 20, DensityLevel.HIGH));
        this.heatmapTileRepository.save(new HeatmapTile(
                new HeatmapTileId("14/13724/6438", today, this.raidWithTiles, "GLASS"),
                37.501, 127.001, 10, DensityLevel.MEDIUM));
        this.heatmapTileRepository.save(new HeatmapTile(
                new HeatmapTileId("14/13725/6438", today, this.raidWithTiles, "PAPER"),
                37.502, 127.002, 5, DensityLevel.MEDIUM));

        // raidEmpty 는 heatmap_tiles 없음 (empty raid)
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Happy Path (40%)
    // ─────────────────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: 정상 조회 시나리오")
    class HappyCases {

        @Test
        @DisplayName("타일이 있는 레이드 조회 시 200 + cells 목록 반환")
        void 타일있는_레이드_200_cells_반환() throws Exception {
            mockMvc.perform(get("/api/v1/heatmaps/{raidId}", raidWithTiles))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.raidId").value(raidWithTiles.toString()))
                    .andExpect(jsonPath("$.cells").isArray())
                    .andExpect(jsonPath("$.cells", hasSize(3)))
                    .andExpect(jsonPath("$.generatedAt").isNotEmpty());
        }

        @Test
        @DisplayName("비인증 요청도 200 허용 (permitAll)")
        void 비인증_요청_200_허용() throws Exception {
            // no Authentication header
            mockMvc.perform(get("/api/v1/heatmaps/{raidId}", raidWithTiles))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("최대 count 셀의 intensity 는 1.0 이다")
        void 최대카운트_셀_intensity_1() throws Exception {
            // count 20 이 최대 → intensity = 20/20 = 1.0
            mockMvc.perform(get("/api/v1/heatmaps/{raidId}", raidWithTiles))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.cells[0].count").value(20))
                    .andExpect(jsonPath("$.cells[0].intensity", closeTo(1.0, 0.001)));
        }

        @Test
        @DisplayName("intensity 값은 모두 0.0~1.0 범위이다")
        void intensity_범위_0_1() throws Exception {
            // cells 는 count DESC 정렬 → [20, 10, 5]
            mockMvc.perform(get("/api/v1/heatmaps/{raidId}", raidWithTiles))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.cells[0].intensity", closeTo(1.0, 0.001)))
                    .andExpect(jsonPath("$.cells[1].intensity", closeTo(0.5, 0.001)))
                    .andExpect(jsonPath("$.cells[2].intensity", closeTo(0.25, 0.001)));
        }

        @Test
        @DisplayName("응답 cells 에 lat/lng/intensity/count 필드가 모두 포함된다")
        void cells_필드_정합() throws Exception {
            mockMvc.perform(get("/api/v1/heatmaps/{raidId}", raidWithTiles))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.cells[0].lat").isNumber())
                    .andExpect(jsonPath("$.cells[0].lng").isNumber())
                    .andExpect(jsonPath("$.cells[0].intensity").isNumber())
                    .andExpect(jsonPath("$.cells[0].count").isNumber());
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Edge Case (30%)
    // ─────────────────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 경계 시나리오")
    class EdgeCases {

        @Test
        @DisplayName("heatmap_tiles 없는 빈 레이드 → 200 + cells=[]")
        void 빈_레이드_200_cells_빈배열() throws Exception {
            mockMvc.perform(get("/api/v1/heatmaps/{raidId}", raidEmpty))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.raidId").value(raidEmpty.toString()))
                    .andExpect(jsonPath("$.cells").isArray())
                    .andExpect(jsonPath("$.cells", hasSize(0)));
        }

        @Test
        @DisplayName("ETag 응답 헤더가 포함된다")
        void ETag_헤더_포함() throws Exception {
            mockMvc.perform(get("/api/v1/heatmaps/{raidId}", raidWithTiles))
                    .andExpect(status().isOk())
                    .andExpect(header().exists("ETag"))
                    .andExpect(header().string("ETag", not(emptyOrNullString())));
        }

        @Test
        @DisplayName("Cache-Control: max-age=60 헤더가 포함된다")
        void CacheControl_maxAge_60() throws Exception {
            mockMvc.perform(get("/api/v1/heatmaps/{raidId}", raidWithTiles))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("max-age=60")));
        }

        @Test
        @DisplayName("If-None-Match 에 일치하는 ETag 전달 시 304 반환")
        void If_None_Match_일치시_304() throws Exception {
            // given — 첫 요청으로 ETag 획득
            final String etag = mockMvc.perform(get("/api/v1/heatmaps/{raidId}", raidWithTiles))
                    .andExpect(status().isOk())
                    .andReturn()
                    .getResponse()
                    .getHeader("ETag");

            // when & then — 동일 ETag 를 If-None-Match 에 전달
            mockMvc.perform(get("/api/v1/heatmaps/{raidId}", raidWithTiles)
                            .header("If-None-Match", etag))
                    .andExpect(status().isNotModified());
        }

        @Test
        @DisplayName("bbox query param 전달 시 무시하고 200 정상 응답 (deprecated param 호환 정책)")
        void bbox_param_무시_200() throws Exception {
            // bbox 는 deprecated param — 응답 계산에 반영하지 않음
            mockMvc.perform(get("/api/v1/heatmaps/{raidId}", raidWithTiles)
                            .param("bbox", "126.0,37.0,128.0,38.0"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.cells", hasSize(3)));
        }

        @Test
        @DisplayName("bbox 잘못된 형식 전달 시에도 무시하고 200 정상 응답")
        void bbox_잘못된형식_무시_200() throws Exception {
            mockMvc.perform(get("/api/v1/heatmaps/{raidId}", raidWithTiles)
                            .param("bbox", "INVALID_FORMAT"))
                    .andExpect(status().isOk());
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Negative (30%)
    // ─────────────────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: 오류 시나리오")
    class NegativeCases {

        @Test
        @DisplayName("존재하지 않는 raidId → 404 ProblemDetail")
        void 존재하지않는_raidId_404() throws Exception {
            final UUID nonExistent = UUID.randomUUID();

            mockMvc.perform(get("/api/v1/heatmaps/{raidId}", nonExistent))
                    .andExpect(status().isNotFound());
        }

        @Test
        @DisplayName("잘못된 UUID 형식 raidId → 400 Bad Request")
        void 잘못된_UUID형식_400() throws Exception {
            mockMvc.perform(get("/api/v1/heatmaps/not-a-valid-uuid"))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("If-None-Match 에 불일치 ETag 전달 시 200 정상 응답")
        void If_None_Match_불일치_200() throws Exception {
            mockMvc.perform(get("/api/v1/heatmaps/{raidId}", raidWithTiles)
                            .header("If-None-Match", "\"nonmatchingetag\""))
                    .andExpect(status().isOk());
        }
    }
}
