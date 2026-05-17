package kr.echoturtle.robotcollection.infrastructure.persistence;

import kr.echoturtle.robotcollection.infrastructure.persistence.enums.DetectionStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@link TrashDetectionRepository} Testcontainers 통합 테스트.
 *
 * <p>Flyway V001~V008 순차 마이그레이션 적용 결과와 Repository CRUD, 파생 메서드, 제약 조건 위반을 검증한다.
 * V008 보정 내용 (size 컬럼명 rename, position_frame_id 추가, 누락 인덱스 5종) 을 중점 검증한다.</p>
 *
 * <p>V001 에서 PostGIS GEOGRAPHY 타입을 사용하므로 postgis/postgis 이미지를 사용한다.</p>
 *
 * <p>Happy : Edge : Negative = 40 : 30 : 30 비율을 준수한다.</p>
 *
 * @since 2026-05-17
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
@ActiveProfiles("integration")
@Tag("integration")
@DisplayName("TrashDetection Repository 통합 테스트")
class TrashDetectionRepositoryIntegrationTest {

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
    private TrashDetectionRepository trashDetectionRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    // ─── 헬퍼 ──────────────────────────────────────────────────────────────────

    private TrashDetectionEntity defaultEntity(final String trashId, final String deviceId) {
        return TrashDetectionEntity.create(
                trashId,
                deviceId,
                null,
                1,
                "PLASTIC",
                DetectionStatus.DETECTED,
                0.9500,
                new TrashDetectionEntity.Position(1.0, 2.0, 0.0),
                null,
                new TrashDetectionEntity.Size(0.3, 0.3, 0.1),
                null,
                OffsetDateTime.now().minusMinutes(1),
                OffsetDateTime.now()
        );
    }

    private TrashDetectionEntity entityWithRaidAndStatus(
            final String trashId,
            final String deviceId,
            final UUID raidId,
            final DetectionStatus status) {
        return TrashDetectionEntity.create(
                trashId,
                deviceId,
                raidId,
                2,
                "METAL",
                status,
                0.8800,
                new TrashDetectionEntity.Position(3.0, 4.0, 0.5),
                null,
                null,
                "https://example.com/image.jpg",
                OffsetDateTime.now().minusMinutes(2),
                OffsetDateTime.now()
        );
    }

    // ─── Happy (40%) ───────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: Flyway V001~V008 마이그레이션 및 기본 CRUD")
    @Transactional
    class MigrationAndCrud {

        @Test
        @DisplayName("ApplicationContext 부팅 시 trash_detection 테이블이 조회된다")
        void 컨텍스트_부팅_후_테이블_존재() {
            final long count = trashDetectionRepository.count();
            assertThat(count).isGreaterThanOrEqualTo(0);
        }

        @Test
        @DisplayName("save + findById 로 저장한 entity 가 정합하게 조회된다")
        void save_후_findById_정합() {
            // given
            final TrashDetectionEntity entity = defaultEntity("trash-001", "device-A");

            // when
            final TrashDetectionEntity saved = trashDetectionRepository.save(entity);

            // then
            assertThat(saved.getId()).isNotNull();
            assertThat(saved.getCreatedAt()).isNotNull();
            assertThat(saved.getUpdatedAt()).isNotNull();

            final Optional<TrashDetectionEntity> found = trashDetectionRepository.findById(saved.getId());
            assertThat(found).isPresent();
            assertThat(found.get().getTrashId()).isEqualTo("trash-001");
            assertThat(found.get().getDeviceId()).isEqualTo("device-A");
            assertThat(found.get().getDetectionStatus()).isEqualTo(DetectionStatus.DETECTED);
            assertThat(found.get().getConfidence()).isEqualTo(0.9500);
        }

        @Test
        @DisplayName("V008: position_frame_id 가 null 전달 시 기본값 'map' 으로 저장된다")
        void v008_position_frame_id_기본값_map() {
            // given — positionFrameId=null 로 생성 (V008 ADD COLUMN DEFAULT 'map')
            final TrashDetectionEntity entity = defaultEntity("trash-f01", "device-F0");

            // when
            final TrashDetectionEntity saved = trashDetectionRepository.saveAndFlush(entity);

            // then — DB 에서 직접 조회하여 position_frame_id 확인
            final String frameId = jdbcTemplate.queryForObject(
                    "SELECT position_frame_id FROM robot_collection.trash_detection WHERE id = ?::uuid",
                    String.class,
                    saved.getId().toString());
            assertThat(frameId).isEqualTo("map");
        }

        @Test
        @DisplayName("V008: position_frame_id 에 명시적 값 전달 시 정합하게 저장된다")
        void v008_position_frame_id_명시적_값() {
            // given
            final TrashDetectionEntity entity = TrashDetectionEntity.create(
                    "trash-f02", "device-F1", null, 1, "PLASTIC",
                    DetectionStatus.DETECTED, 0.9000,
                    new TrashDetectionEntity.Position(0.0, 0.0, 0.0),
                    "odom",
                    new TrashDetectionEntity.Size(0.1, 0.1, 0.1),
                    null,
                    OffsetDateTime.now().minusMinutes(1), OffsetDateTime.now());

            // when
            final TrashDetectionEntity saved = trashDetectionRepository.saveAndFlush(entity);

            // then
            final String frameId = jdbcTemplate.queryForObject(
                    "SELECT position_frame_id FROM robot_collection.trash_detection WHERE id = ?::uuid",
                    String.class,
                    saved.getId().toString());
            assertThat(frameId).isEqualTo("odom");
        }

        @Test
        @DisplayName("V008: size_dx/dy/dz 컬럼이 테이블에 존재한다")
        void v008_size_dx_dy_dz_컬럼_존재() {
            // when — information_schema 로 V008 rename 결과 직접 확인
            final List<String> columns = jdbcTemplate.queryForList(
                    "SELECT column_name FROM information_schema.columns "
                    + "WHERE table_schema = 'robot_collection' AND table_name = 'trash_detection' "
                    + "AND column_name IN ('size_dx','size_dy','size_dz') "
                    + "ORDER BY column_name",
                    String.class);

            // then
            assertThat(columns).containsExactlyInAnyOrder("size_dx", "size_dy", "size_dz");
        }

        @Test
        @DisplayName("V008: 구 컬럼명 size_w/h/d 가 테이블에 존재하지 않는다")
        void v008_구_컬럼명_size_w_h_d_없음() {
            // when
            final List<String> columns = jdbcTemplate.queryForList(
                    "SELECT column_name FROM information_schema.columns "
                    + "WHERE table_schema = 'robot_collection' AND table_name = 'trash_detection' "
                    + "AND column_name IN ('size_w','size_h','size_d') "
                    + "ORDER BY column_name",
                    String.class);

            // then — V008 rename 이후 구 컬럼명은 없어야 함
            assertThat(columns).isEmpty();
        }

        @Test
        @DisplayName("Position 과 Size 필드가 저장 후 정합하게 복원된다")
        void position_size_필드_정합() {
            // given
            final TrashDetectionEntity entity = defaultEntity("trash-002", "device-B");

            // when
            final TrashDetectionEntity saved = trashDetectionRepository.save(entity);
            trashDetectionRepository.flush();

            final Optional<TrashDetectionEntity> found = trashDetectionRepository.findById(saved.getId());

            // then
            assertThat(found).isPresent();
            final TrashDetectionEntity.Position pos = found.get().getPosition();
            assertThat(pos.x()).isEqualTo(1.0);
            assertThat(pos.y()).isEqualTo(2.0);
            assertThat(pos.z()).isEqualTo(0.0);

            final TrashDetectionEntity.Size size = found.get().getSize();
            assertThat(size).isNotNull();
            assertThat(size.w()).isEqualTo(0.3);
        }

        @Test
        @DisplayName("size 필드가 모두 null 인 entity 저장 후 getSize() 는 null 을 반환한다")
        void size_null_entity_저장() {
            // given
            final TrashDetectionEntity entity = TrashDetectionEntity.create(
                    "trash-003", "device-C", null, 3, "GLASS", DetectionStatus.TRACKED, 0.7500,
                    new TrashDetectionEntity.Position(0.0, 0.0, 0.0),
                    null, null, null,
                    OffsetDateTime.now().minusMinutes(1), OffsetDateTime.now());

            // when
            final TrashDetectionEntity saved = trashDetectionRepository.save(entity);
            trashDetectionRepository.flush();
            final Optional<TrashDetectionEntity> found = trashDetectionRepository.findById(saved.getId());

            // then
            assertThat(found).isPresent();
            assertThat(found.get().getSize()).isNull();
        }
    }

    // ─── Edge (30%) ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: V008 인덱스 존재 + 파생 메서드 동작")
    class EdgeCases {

        @Test
        @DisplayName("V008: 5종 누락 인덱스가 모두 존재한다")
        void v008_누락_인덱스_5종_존재() {
            // when — information_schema 로 인덱스 존재 확인 (pg_indexes 뷰 사용)
            final List<String> indexes = jdbcTemplate.queryForList(
                    "SELECT indexname FROM pg_indexes "
                    + "WHERE schemaname = 'robot_collection' AND tablename = 'trash_detection' "
                    + "AND indexname IN ("
                    + "  'idx_trash_detection_status_observed',"
                    + "  'idx_trash_detection_device_observed',"
                    + "  'idx_trash_detection_raid_class',"
                    + "  'idx_trash_detection_raid_id_id',"
                    + "  'idx_trash_detection_raid_class_image'"
                    + ") ORDER BY indexname",
                    String.class);

            // then
            assertThat(indexes).containsExactlyInAnyOrder(
                    "idx_trash_detection_status_observed",
                    "idx_trash_detection_device_observed",
                    "idx_trash_detection_raid_class",
                    "idx_trash_detection_raid_id_id",
                    "idx_trash_detection_raid_class_image");
        }

        @Test
        @DisplayName("countByRaidIdAndDetectionStatusNot 은 LOST 제외 건수만 반환한다")
        @Transactional
        void count_LOST_제외_집계() {
            // given
            final UUID raidId = UUID.randomUUID();
            trashDetectionRepository.save(entityWithRaidAndStatus("t-e01", "d-X", raidId, DetectionStatus.DETECTED));
            trashDetectionRepository.save(entityWithRaidAndStatus("t-e02", "d-X", raidId, DetectionStatus.TRACKED));
            trashDetectionRepository.save(entityWithRaidAndStatus("t-e03", "d-X", raidId, DetectionStatus.LOST));
            trashDetectionRepository.flush();

            // when
            final long count = trashDetectionRepository.countByRaidIdAndDetectionStatusNot(raidId, DetectionStatus.LOST);

            // then — DETECTED(1) + TRACKED(1) = 2, LOST 제외
            assertThat(count).isEqualTo(2);
        }

        @Test
        @DisplayName("countByRaidIdAndDetectionStatusNot 은 raid 에 해당 row 가 없으면 0 을 반환한다")
        @Transactional
        void count_빈_raid_0_반환() {
            // given
            final UUID emptyRaidId = UUID.randomUUID();

            // when
            final long count = trashDetectionRepository.countByRaidIdAndDetectionStatusNot(
                    emptyRaidId, DetectionStatus.LOST);

            // then
            assertThat(count).isZero();
        }

        @Test
        @DisplayName("findByDeviceIdAndTrashId 는 저장된 entity 를 정합하게 조회한다")
        @Transactional
        void findByDeviceIdAndTrashId_정합_조회() {
            // given
            final TrashDetectionEntity entity = defaultEntity("trash-edge01", "device-E");
            trashDetectionRepository.save(entity);
            trashDetectionRepository.flush();

            // when
            final Optional<TrashDetectionEntity> found =
                    trashDetectionRepository.findByDeviceIdAndTrashId("device-E", "trash-edge01");

            // then
            assertThat(found).isPresent();
            assertThat(found.get().getTrashId()).isEqualTo("trash-edge01");
        }

        @Test
        @DisplayName("findByDeviceIdAndTrashId 는 존재하지 않으면 empty 를 반환한다")
        void findByDeviceIdAndTrashId_없으면_empty() {
            // when
            final Optional<TrashDetectionEntity> found =
                    trashDetectionRepository.findByDeviceIdAndTrashId("not-exist", "not-exist");

            // then
            assertThat(found).isEmpty();
        }

        @Test
        @DisplayName("applyDetectionStatus 호출 후 상태가 갱신된다")
        @Transactional
        void applyDetectionStatus_상태_갱신() {
            // given
            final TrashDetectionEntity entity = defaultEntity("trash-edge02", "device-F");
            trashDetectionRepository.save(entity);
            trashDetectionRepository.flush();

            final TrashDetectionEntity persisted =
                    trashDetectionRepository.findByDeviceIdAndTrashId("device-F", "trash-edge02")
                            .orElseThrow();
            final OffsetDateTime before = persisted.getUpdatedAt();

            // when
            persisted.applyDetectionStatus(DetectionStatus.TRACKED, OffsetDateTime.now().plusSeconds(1));
            trashDetectionRepository.flush();

            // then
            final TrashDetectionEntity updated =
                    trashDetectionRepository.findById(persisted.getId()).orElseThrow();
            assertThat(updated.getDetectionStatus()).isEqualTo(DetectionStatus.TRACKED);
            assertThat(updated.getUpdatedAt()).isAfterOrEqualTo(before);
        }
    }

    // ─── Negative (30%) ────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: DB 제약 위반")
    class NegativeCases {

        @Test
        @DisplayName("동일 (device_id, trash_id) 로 두 번 저장하면 DataIntegrityViolationException 이 발생한다")
        void 중복_device_trash_id_UNIQUE_위반() {
            // given
            final TrashDetectionEntity first = defaultEntity("trash-n01", "device-N");
            trashDetectionRepository.saveAndFlush(first);

            final TrashDetectionEntity duplicate = defaultEntity("trash-n01", "device-N");

            // when & then
            assertThatThrownBy(() -> trashDetectionRepository.saveAndFlush(duplicate))
                    .isInstanceOf(DataIntegrityViolationException.class);
        }

        @Test
        @DisplayName("confidence 가 1.0 초과이면 CHECK constraint 위반으로 DataIntegrityViolationException 이 발생한다")
        void confidence_초과_CHECK_위반() {
            // given — confidence 1.5 는 DB 제약 위반
            final TrashDetectionEntity entity = TrashDetectionEntity.create(
                    "trash-n02", "device-N2", null, 1, "PLASTIC",
                    DetectionStatus.DETECTED,
                    1.5000,                  // 위반값
                    new TrashDetectionEntity.Position(0.0, 0.0, 0.0),
                    null, null, null,
                    OffsetDateTime.now().minusMinutes(1), OffsetDateTime.now());

            // when & then
            assertThatThrownBy(() -> trashDetectionRepository.saveAndFlush(entity))
                    .isInstanceOf(DataIntegrityViolationException.class);
        }

        @Test
        @DisplayName("confidence 가 음수이면 CHECK constraint 위반으로 DataIntegrityViolationException 이 발생한다")
        void confidence_음수_CHECK_위반() {
            // given
            final TrashDetectionEntity entity = TrashDetectionEntity.create(
                    "trash-n03", "device-N3", null, 1, "PLASTIC",
                    DetectionStatus.DETECTED,
                    -0.1000,                 // 위반값
                    new TrashDetectionEntity.Position(0.0, 0.0, 0.0),
                    null, null, null,
                    OffsetDateTime.now().minusMinutes(1), OffsetDateTime.now());

            // when & then
            assertThatThrownBy(() -> trashDetectionRepository.saveAndFlush(entity))
                    .isInstanceOf(DataIntegrityViolationException.class);
        }

        @Test
        @DisplayName("findById 로 존재하지 않는 UUID 를 조회하면 empty 를 반환한다")
        void findById_존재하지않음_empty() {
            // when
            final Optional<TrashDetectionEntity> result = trashDetectionRepository.findById(UUID.randomUUID());

            // then
            assertThat(result).isEmpty();
        }
    }
}
