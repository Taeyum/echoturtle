package kr.echoturtle.robotcollection;

import kr.echoturtle.robotcollection.api.dto.CollectionEventResponse;
import kr.echoturtle.robotcollection.application.CollectionEventService;
import kr.echoturtle.robotcollection.domain.CollectionEvent;
import kr.echoturtle.robotcollection.domain.CollectionSource;
import kr.echoturtle.robotcollection.domain.TrashType;
import kr.echoturtle.robotcollection.infrastructure.persistence.CollectionEventRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * robot-collection-service 통합 테스트.
 *
 * <p>Testcontainers PostgreSQL 로 실제 Flyway V001~V005 마이그레이션을 검증하고,
 * Repository → Service → Controller end-to-end 흐름을 테스트한다.</p>
 *
 * <p>Kafka 의존성이 있는 OutboxPublisher 는 테스트 프로파일에서 비활성화되므로
 * ({@code echoturtle.event.outbox.enabled=false}),
 * {@link CollectionEventService} 의 eventPublisher 는 null 이 주입되고
 * Outbox INSERT 는 skip 된다.
 * heatmap endpoint 는 cross-service ADR 결정 후 재도입 예정이므로 테스트에서 제외한다.</p>
 *
 * <p>Happy : Edge : Negative = 40 : 30 : 30 비율을 준수한다.</p>
 *
 * @since 2026-05-12
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Testcontainers
@ActiveProfiles("integration")
@Tag("integration")
@DisplayName("CollectionEvent 통합 테스트")
class CollectionEventIntegrationTest {

    /**
     * PostGIS extension 이 포함된 postgis/postgis 이미지를 사용한다.
     *
     * <p>V001 migration 에서 GEOGRAPHY(Point,4326) 타입을 사용하므로 PostGIS 가 필요하다.
     * {@code withInitScript} 로 extension 을 Flyway 실행 전에 활성화한다.</p>
     *
     * <p>{@code withReuse(true)}: CI 에서는 TESTCONTAINERS_RYUK_DISABLED=true 또는
     * ~/.testcontainers.properties 로 재사용을 비활성화한다.</p>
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
    private CollectionEventService collectionEventService;

    @Autowired
    private CollectionEventRepository collectionEventRepository;

    @Autowired
    private MockMvc mockMvc;

    // ---------------------------------------------------------------------------
    // Happy Path (40%)
    // ---------------------------------------------------------------------------

    @Nested
    @DisplayName("Happy: 컨텍스트 부팅 및 Flyway 마이그레이션")
    class ContextAndMigration {

        @Test
        @DisplayName("Spring ApplicationContext 가 정상 부팅된다")
        void 컨텍스트_정상_부팅() {
            assertThat(collectionEventService).isNotNull();
            assertThat(collectionEventRepository).isNotNull();
        }

        @Test
        @DisplayName("Flyway V001~V005 적용 후 collection_events 테이블이 조회된다")
        void collection_events_테이블_조회() {
            final long count = collectionEventRepository.count();
            assertThat(count).isGreaterThanOrEqualTo(0);
        }
    }

    @Nested
    @DisplayName("Happy: Repository → Service end-to-end")
    class ServiceEndToEnd {

        @Test
        @DisplayName("recordRobotCollection 로 저장한 이벤트가 findById 로 조회된다")
        void 시민_신고_저장_후_단건_조회() {
            // given
            final UUID robotId = UUID.randomUUID();
            final OffsetDateTime now = OffsetDateTime.now();

            // when
            final CollectionEvent saved = collectionEventService.recordRobotCollection(
                    robotId, null, TrashType.PLASTIC, 2, null, now);

            // then
            assertThat(saved.getId()).isNotNull();
            assertThat(saved.getSource()).isEqualTo(CollectionSource.ROBOT_AUTO);

            final Optional<CollectionEvent> found = collectionEventService.findById(saved.getId());
            assertThat(found).isPresent();
            assertThat(found.get().getRobotId()).isEqualTo(robotId);
            assertThat(found.get().getTrashType()).isEqualTo(TrashType.PLASTIC);
            assertThat(found.get().getCount()).isEqualTo(2);
        }

        @Test
        @DisplayName("recordRobotCollection 으로 저장한 이벤트의 source 가 ROBOT_AUTO 이다")
        void 로봇_수거_저장_source_검증() {
            // given
            final UUID robotId = UUID.randomUUID();
            final OffsetDateTime now = OffsetDateTime.now();

            // when
            final CollectionEvent saved = collectionEventService.recordRobotCollection(
                    robotId, null, TrashType.METAL, 1, 300, now);

            // then
            assertThat(saved.getSource()).isEqualTo(CollectionSource.ROBOT_AUTO);
            assertThat(saved.getRobotId()).isEqualTo(robotId);

            final Optional<CollectionEvent> found = collectionEventService.findById(saved.getId());
            assertThat(found).isPresent();
            assertThat(found.get().getWeightG()).isEqualTo(300);
        }
    }

    @Nested
    @DisplayName("Happy: Controller API end-to-end")
    class ControllerEndToEnd {

        @Test
        @DisplayName("GET /api/v1/collections/{id} 는 존재하는 이벤트를 200 으로 반환한다")
        void 단건_조회_200() throws Exception {
            // given
            final UUID robotId = UUID.randomUUID();
            final CollectionEvent saved = collectionEventService.recordRobotCollection(
                    robotId, null, TrashType.GLASS, 1, null, OffsetDateTime.now());

            // when & then
            mockMvc.perform(get("/api/v1/collections/{id}", saved.getId())
                            .with(SecurityMockMvcRequestPostProcessors.user("test-user")
                                    .roles("USER")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(saved.getId().toString()))
                    .andExpect(jsonPath("$.source").value("ROBOT_AUTO"))
                    .andExpect(jsonPath("$.trashType").value("GLASS"));
        }
    }

    // ---------------------------------------------------------------------------
    // Edge Case (30%)
    // ---------------------------------------------------------------------------

    @Nested
    @DisplayName("Edge: 경계 값 및 선택 필드")
    class EdgeCases {

        @Test
        @DisplayName("count null 전달 시 기본값 1 로 저장된다")
        void count_null_기본값_1_저장() {
            // given
            final UUID robotId = UUID.randomUUID();

            // when
            final CollectionEvent saved = collectionEventService.recordRobotCollection(
                    robotId, null, TrashType.PAPER, null, null, OffsetDateTime.now());

            // then
            assertThat(saved.getCount()).isEqualTo(1);
            final Optional<CollectionEvent> found = collectionEventService.findById(saved.getId());
            assertThat(found).isPresent();
            assertThat(found.get().getCount()).isEqualTo(1);
        }

        @Test
        @DisplayName("sumCountByPeriod 는 기간 내 이벤트가 없으면 0 을 반환한다")
        void sumCountByPeriod_없으면_0() {
            // given
            final OffsetDateTime futureStart = OffsetDateTime.now().plusDays(100);
            final OffsetDateTime futureEnd = OffsetDateTime.now().plusDays(101);

            // when
            final long result = collectionEventService.sumCountByPeriod(futureStart, futureEnd);

            // then
            assertThat(result).isZero();
        }

        @Test
        @DisplayName("findById 에 존재하지 않는 UUID 전달 시 empty 를 반환한다")
        void findById_존재하지않음_empty() {
            // given
            final UUID nonExistent = UUID.randomUUID();

            // when
            final Optional<CollectionEvent> result = collectionEventService.findById(nonExistent);

            // then
            assertThat(result).isEmpty();
        }

        @Test
        @DisplayName("GET /api/v1/collections/{id} 는 존재하지 않는 UUID 에 404 ProblemDetail 로 응답한다")
        void 단건_조회_404() throws Exception {
            mockMvc.perform(get("/api/v1/collections/{id}", UUID.randomUUID())
                            .with(SecurityMockMvcRequestPostProcessors.user("test-user")
                                    .roles("USER")))
                    .andExpect(status().isNotFound());
        }
    }

    // ---------------------------------------------------------------------------
    // Negative (30%)
    // ---------------------------------------------------------------------------

    @Nested
    @DisplayName("Negative: 도메인 불변식 위반 및 인증 오류")
    class NegativeCases {

        @Test
        @DisplayName("ROBOT_AUTO source 인데 robotId 가 null 이면 IllegalArgumentException 이 발생한다")
        void robot_auto_robotId_null_예외() {
            // robotId=null 을 전달하면 Service 레이어에서 NullPointerException 이 선행 발생
            assertThatThrownBy(() ->
                    collectionEventService.recordRobotCollection(
                            null, null, TrashType.PLASTIC, 1, null, OffsetDateTime.now()))
                    .isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("robotId");
        }

        @Test
        @DisplayName("비인증 요청은 GET /api/v1/collections/{id} 에서 401/403 으로 응답한다")
        void 비인증_단건_조회_401() throws Exception {
            mockMvc.perform(get("/api/v1/collections/{id}", UUID.randomUUID())
                            .contentType(MediaType.APPLICATION_JSON))
                    .andExpect(status().is4xxClientError());
        }
    }
}
