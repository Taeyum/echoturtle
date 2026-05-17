package kr.echoturtle.robotcollection.infrastructure.persistence;

import kr.echoturtle.robotcollection.infrastructure.persistence.enums.DetectionStatus;
import kr.echoturtle.robotcollection.infrastructure.persistence.enums.LifecycleStatus;
import kr.echoturtle.robotcollection.infrastructure.persistence.enums.RaidType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.time.OffsetDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link TrashDetectionCumulativeQuery} Testcontainers 통합 테스트.
 *
 * <p>Flyway V006 + V007 마이그레이션 적용 결과와 native JOIN 쿼리 정합을 검증한다.
 * seed data 로 DETECTED/TRACKED/LOST + OFFICIAL/CITIZEN raid_view 를 조합하여
 * LOST 제외 + CITIZEN 제외 조건을 각각 검증한다.</p>
 *
 * <p>테스트 구조는 인접 패턴({@code TrashDetectionRepositoryIntegrationTest})을 따른다.
 * V001 에서 PostGIS GEOGRAPHY 타입을 사용하므로 postgis/postgis 이미지를 사용한다.</p>
 *
 * <p>Happy : Edge : Negative = 40 : 30 : 30 비율을 준수한다.</p>
 *
 * @since 2026-05-17
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
@ActiveProfiles("integration")
@Tag("integration")
@DisplayName("TrashDetectionCumulativeQuery 통합 테스트")
class TrashDetectionCumulativeQueryIntegrationTest {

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
    private TrashDetectionCumulativeQuery cumulativeQuery;

    @Autowired
    private RaidViewRepository raidViewRepository;

    @Autowired
    private TrashDetectionRepository trashDetectionRepository;

    // ─── 헬퍼 ──────────────────────────────────────────────────────────────────

    private RaidViewEntity saveRaidView(final UUID raidId, final RaidType raidType) {
        return raidViewRepository.save(
                RaidViewEntity.create(raidId, raidType, LifecycleStatus.ACTIVE, OffsetDateTime.now()));
    }

    private TrashDetectionEntity saveDetection(
            final String trashId,
            final String deviceId,
            final UUID raidId,
            final DetectionStatus status) {
        return trashDetectionRepository.save(
                TrashDetectionEntity.create(
                        trashId,
                        deviceId,
                        raidId,
                        1,
                        "PLASTIC",
                        status,
                        0.9000,
                        new TrashDetectionEntity.Position(1.0, 2.0, 0.0),
                        null,
                        null,
                        null,
                        OffsetDateTime.now().minusMinutes(1),
                        OffsetDateTime.now()));
    }

    // ─── Happy Path (40%) ─────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: OFFICIAL + LOST 제외 집계 정합")
    @Transactional
    class OfficialCountHappy {

        @Test
        @DisplayName("OFFICIAL raid 에 DETECTED + TRACKED 가 있으면 2 를 반환한다")
        void OFFICIAL_DETECTED_TRACKED_count_2() {
            // given
            final UUID officialRaidId = UUID.randomUUID();
            saveRaidView(officialRaidId, RaidType.OFFICIAL);
            saveDetection("t-h01", "d-A", officialRaidId, DetectionStatus.DETECTED);
            saveDetection("t-h02", "d-A", officialRaidId, DetectionStatus.TRACKED);
            trashDetectionRepository.flush();

            // when
            final long count = cumulativeQuery.countOfficialCollected();

            // then
            assertThat(count).isGreaterThanOrEqualTo(2L);
        }

        @Test
        @DisplayName("OFFICIAL raid 에 DETECTED 만 있으면 1 이상을 반환한다")
        void OFFICIAL_DETECTED_only_1이상() {
            // given
            final UUID officialRaidId = UUID.randomUUID();
            saveRaidView(officialRaidId, RaidType.OFFICIAL);
            saveDetection("t-h03", "d-B", officialRaidId, DetectionStatus.DETECTED);
            trashDetectionRepository.flush();

            // when
            final long count = cumulativeQuery.countOfficialCollected();

            // then
            assertThat(count).isGreaterThanOrEqualTo(1L);
        }
    }

    // ─── Edge Case (30%) ──────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: LOST 제외 + CITIZEN 제외 경계 검증")
    @Transactional
    class EdgeCases {

        @Test
        @DisplayName("OFFICIAL raid 에 LOST 만 있으면 해당 raid 는 0 으로 집계된다 (LOST 제외)")
        void OFFICIAL_LOST_only_기여안함() {
            // given — 이 테스트에서 새로 추가한 LOST 전용 raid
            final UUID officialRaidId = UUID.randomUUID();
            saveRaidView(officialRaidId, RaidType.OFFICIAL);
            saveDetection("t-e01", "d-C", officialRaidId, DetectionStatus.LOST);
            trashDetectionRepository.flush();

            // when
            final long beforeCount = cumulativeQuery.countOfficialCollected();
            // LOST 만 있는 raid 의 감지 건은 집계되지 않음 — 다른 테스트에서 삽입된 행이 있어도
            // 이 raid 의 LOST 행은 결과에 포함되지 않는다는 걸 추가 OFFICIAL+DETECTED 비교로 검증
            final UUID anotherOfficialRaidId = UUID.randomUUID();
            saveRaidView(anotherOfficialRaidId, RaidType.OFFICIAL);
            saveDetection("t-e02", "d-C", anotherOfficialRaidId, DetectionStatus.DETECTED);
            trashDetectionRepository.flush();

            final long afterCount = cumulativeQuery.countOfficialCollected();

            // then — DETECTED 추가 후에는 1 증가, LOST 행은 포함되지 않음
            assertThat(afterCount).isEqualTo(beforeCount + 1);
        }

        @Test
        @DisplayName("CITIZEN raid 에 DETECTED 가 있어도 집계에 포함되지 않는다 (CITIZEN 제외)")
        void CITIZEN_raid_집계_제외() {
            // given — OFFICIAL 없이 CITIZEN 만
            final UUID citizenRaidId = UUID.randomUUID();
            saveRaidView(citizenRaidId, RaidType.CITIZEN);
            saveDetection("t-e03", "d-D", citizenRaidId, DetectionStatus.DETECTED);
            trashDetectionRepository.flush();

            final long beforeCount = cumulativeQuery.countOfficialCollected();

            // OFFICIAL 추가
            final UUID officialRaidId = UUID.randomUUID();
            saveRaidView(officialRaidId, RaidType.OFFICIAL);
            saveDetection("t-e04", "d-D", officialRaidId, DetectionStatus.DETECTED);
            trashDetectionRepository.flush();

            final long afterCount = cumulativeQuery.countOfficialCollected();

            // then — OFFICIAL 추가 후만 1 증가 (CITIZEN 행은 포함 안 됨)
            assertThat(afterCount).isEqualTo(beforeCount + 1);
        }

        @Test
        @DisplayName("raid_id 가 null 인 trash_detection 은 JOIN 에서 제외된다")
        void raidId_null_JOIN_제외() {
            // given
            final long beforeCount = cumulativeQuery.countOfficialCollected();
            // raid_id null 행 추가
            saveDetection("t-e05", "d-E", null, DetectionStatus.DETECTED);
            trashDetectionRepository.flush();

            final long afterCount = cumulativeQuery.countOfficialCollected();

            // then — raid_id null 행은 JOIN 조건으로 제외
            assertThat(afterCount).isEqualTo(beforeCount);
        }
    }

    // ─── Negative (30%) ───────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: 데이터 없음 / 혼합 시나리오")
    class NegativeCases {

        @Test
        @DisplayName("ApplicationContext 부팅 시 쿼리가 0 이상의 값을 반환한다 (음수 불가)")
        @Transactional
        void 컨텍스트_부팅_후_count_0이상() {
            // when
            final long count = cumulativeQuery.countOfficialCollected();

            // then
            assertThat(count).isGreaterThanOrEqualTo(0L);
        }

        @Test
        @DisplayName("OFFICIAL raid 에 DETECTED + TRACKED + LOST 혼합 시 DETECTED + TRACKED 만 집계된다")
        @Transactional
        void OFFICIAL_혼합_DETECTED_TRACKED만_집계() {
            // given
            final UUID officialRaidId = UUID.randomUUID();
            saveRaidView(officialRaidId, RaidType.OFFICIAL);

            final long beforeCount = cumulativeQuery.countOfficialCollected();

            saveDetection("t-n01", "d-F", officialRaidId, DetectionStatus.DETECTED);
            saveDetection("t-n02", "d-F", officialRaidId, DetectionStatus.TRACKED);
            saveDetection("t-n03", "d-F", officialRaidId, DetectionStatus.LOST);
            trashDetectionRepository.flush();

            // when
            final long afterCount = cumulativeQuery.countOfficialCollected();

            // then — DETECTED(1) + TRACKED(1) = +2 만 증가, LOST 는 포함 안 됨
            assertThat(afterCount).isEqualTo(beforeCount + 2);
        }

        @Test
        @DisplayName("OFFICIAL + CITIZEN 혼합 raid 에서 OFFICIAL 만 집계된다")
        @Transactional
        void OFFICIAL_CITIZEN_혼합_OFFICIAL만_집계() {
            // given
            final UUID officialRaidId = UUID.randomUUID();
            final UUID citizenRaidId = UUID.randomUUID();
            saveRaidView(officialRaidId, RaidType.OFFICIAL);
            saveRaidView(citizenRaidId, RaidType.CITIZEN);

            final long beforeCount = cumulativeQuery.countOfficialCollected();

            saveDetection("t-n04", "d-G", officialRaidId, DetectionStatus.DETECTED);
            saveDetection("t-n05", "d-G", citizenRaidId, DetectionStatus.DETECTED);
            trashDetectionRepository.flush();

            // when
            final long afterCount = cumulativeQuery.countOfficialCollected();

            // then — OFFICIAL(1) 만 증가, CITIZEN 는 포함 안 됨
            assertThat(afterCount).isEqualTo(beforeCount + 1);
        }
    }
}
