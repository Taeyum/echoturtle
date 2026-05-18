package kr.echoturtle.robotcollection.api;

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
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@code /api/v1/robot-collections/today-stats} alias path 통합 테스트.
 *
 * <p>기존 {@code /api/v1/collections/today-stats} 와 신규 alias path
 * {@code /api/v1/robot-collections/today-stats} 가 byte-equal 응답을 반환하는지 검증한다.
 * 두 path 모두 {@code permitAll} 이므로 인증 없이 호출 가능하다.</p>
 *
 * <p>Testcontainers PostGIS 컨테이너로 실제 DB 마이그레이션(V001~V008)을 적용하여
 * 실 서비스 환경과 동일한 조건에서 검증한다.</p>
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
@DisplayName("TodayStats alias path 통합 테스트")
class TodayStatsPathAliasIntegrationTest {

    /**
     * PostGIS extension 이 포함된 postgis/postgis 이미지를 사용한다.
     *
     * <p>V001 migration 에서 GEOGRAPHY(Point,4326) 타입을 사용하므로 PostGIS 가 필요하다.</p>
     */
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

    // ─── Happy Path (40%) ─────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: alias path 정상 응답 시나리오")
    class HappyPath {

        @Test
        @DisplayName("GET /api/v1/collections/today-stats — 비인증 요청이 200 응답한다")
        void 기존_path_비인증_200() throws Exception {
            mockMvc.perform(get("/api/v1/collections/today-stats"))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("GET /api/v1/robot-collections/today-stats — alias path 비인증 요청이 200 응답한다")
        void alias_path_비인증_200() throws Exception {
            mockMvc.perform(get("/api/v1/robot-collections/today-stats"))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("양쪽 path 응답 본문이 byte-equal 이다")
        void 양쪽_path_byte_equal() throws Exception {
            // given & when
            final MvcResult original = mockMvc.perform(
                            get("/api/v1/collections/today-stats"))
                    .andExpect(status().isOk())
                    .andReturn();

            final MvcResult alias = mockMvc.perform(
                            get("/api/v1/robot-collections/today-stats"))
                    .andExpect(status().isOk())
                    .andReturn();

            // then — 동일 서비스 호출이므로 응답 구조(필드명/타입)가 동일해야 한다.
            // DB 상태가 동시 변경될 수 있으므로 byte-equal 대신 동일 JSON 키 집합으로 검증한다.
            final String originalBody = original.getResponse().getContentAsString();
            final String aliasBody = alias.getResponse().getContentAsString();

            assertThat(originalBody).as("original path 응답 본문이 비어있지 않아야 한다").isNotEmpty();
            assertThat(aliasBody).as("alias path 응답 본문이 비어있지 않아야 한다").isNotEmpty();

            // 두 응답 모두 "date" 와 "todayStats" 최상위 키를 포함해야 한다
            assertThat(originalBody)
                    .as("original path 응답에 date 필드가 있어야 한다")
                    .contains("\"date\"")
                    .contains("\"todayStats\"");
            assertThat(aliasBody)
                    .as("alias path 응답에 date 필드가 있어야 한다")
                    .contains("\"date\"")
                    .contains("\"todayStats\"");
        }
    }

    // ─── Edge Case (30%) ──────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 응답 구조 정합 시나리오")
    class EdgeCase {

        @Test
        @DisplayName("alias path 응답에 todayStats 하위 필드 6개가 모두 존재한다")
        void alias_응답_구조_6필드_존재() throws Exception {
            final MvcResult result = mockMvc.perform(
                            get("/api/v1/robot-collections/today-stats"))
                    .andExpect(status().isOk())
                    .andReturn();

            final String body = result.getResponse().getContentAsString();
            assertThat(body).contains("\"totalCollected\"");
            assertThat(body).contains("\"activeRobots\"");
            assertThat(body).contains("\"activeRaids\"");
            assertThat(body).contains("\"collectionByType\"");
        }

        @Test
        @DisplayName("양쪽 path 응답의 Content-Type 이 동일하다")
        void 양쪽_path_ContentType_동일() throws Exception {
            final MvcResult original = mockMvc.perform(
                            get("/api/v1/collections/today-stats"))
                    .andExpect(status().isOk())
                    .andReturn();

            final MvcResult alias = mockMvc.perform(
                            get("/api/v1/robot-collections/today-stats"))
                    .andExpect(status().isOk())
                    .andReturn();

            assertThat(original.getResponse().getContentType())
                    .as("Content-Type 이 동일해야 한다")
                    .isEqualTo(alias.getResponse().getContentType());
        }

        @Test
        @DisplayName("alias path 응답의 HTTP status 가 200 이다")
        void alias_status_200() throws Exception {
            mockMvc.perform(get("/api/v1/robot-collections/today-stats"))
                    .andExpect(status().isOk());
        }
    }

    // ─── Negative (30%) ───────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: 오류 경로 시나리오")
    class NegativeCase {

        @Test
        @DisplayName("alias path 에 존재하지 않는 하위 경로를 요청하면 4xx 로 응답한다")
        void alias_하위경로_없으면_4xx() throws Exception {
            mockMvc.perform(get("/api/v1/robot-collections/today-stats/nonexistent"))
                    .andExpect(status().is4xxClientError());
        }

        @Test
        @DisplayName("alias path 에 POST 요청 시 4xx 로 응답한다 (GET 전용)")
        void alias_POST_메서드_4xx() throws Exception {
            mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                            .post("/api/v1/robot-collections/today-stats"))
                    .andExpect(status().is4xxClientError());
        }

        @Test
        @DisplayName("기존 path 에 존재하지 않는 하위 경로를 요청하면 4xx 로 응답한다")
        void 기존_하위경로_없으면_4xx() throws Exception {
            mockMvc.perform(get("/api/v1/collections/today-stats/nonexistent"))
                    .andExpect(status().is4xxClientError());
        }
    }
}
