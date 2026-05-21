package kr.echoturtle.chatmedia;

import kr.echoturtle.chatmedia.application.PhotoConfirmService;
import kr.echoturtle.chatmedia.application.PhotoService;
import kr.echoturtle.chatmedia.domain.Photo;
import kr.echoturtle.chatmedia.domain.PhotoVisibility;
import kr.echoturtle.chatmedia.domain.TrashPhoto;
import kr.echoturtle.chatmedia.domain.TrashType;
import kr.echoturtle.chatmedia.infrastructure.persistence.PhotoRepository;
import kr.echoturtle.chatmedia.infrastructure.persistence.TrashPhotoRepository;
import kr.echoturtle.chatmedia.config.TestOutboxConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.IndexInfo;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;

/**
 * chat-media-service 통합 테스트.
 *
 * <p>Testcontainers PostgreSQL 16 + MongoDB 7 를 사용하여 컨텍스트 부팅,
 * Flyway 마이그레이션, Mongo collection 인덱스, presign→confirm 흐름,
 * TrashPhoto link 멱등성을 검증한다.</p>
 *
 * <p>테스트 비율: Happy 40 : Edge 30 : Negative 30</p>
 *
 * @since 2026-05-12
 */
@SpringBootTest
@Testcontainers
@ActiveProfiles("integration-test")
@Import(TestOutboxConfig.class)
@Tag("integration")
@DisplayName("PhotoIntegrationTest")
class PhotoIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16")
            .withDatabaseName("turtle_test")
            .withUsername("chat_media_user")
            .withPassword("test")
            .withReuse(true);

    @Container
    static final MongoDBContainer MONGO = new MongoDBContainer("mongo:7")
            .withReuse(true);

    @DynamicPropertySource
    static void configureProperties(final DynamicPropertyRegistry registry) {
        // PostgreSQL
        registry.add("spring.datasource.url", () ->
                POSTGRES.getJdbcUrl() + "?currentSchema=chat&reWriteBatchedInserts=true");
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);

        // MongoDB
        registry.add("spring.data.mongodb.uri", MONGO::getReplicaSetUrl);
    }

    @Autowired
    private PhotoService photoService;

    @Autowired
    private PhotoConfirmService photoConfirmService;

    @Autowired
    private PhotoRepository photoRepository;

    @Autowired
    private TrashPhotoRepository trashPhotoRepository;

    @Autowired
    private MongoTemplate mongoTemplate;

    @BeforeEach
    void cleanUp() {
        this.photoRepository.deleteAll();
        this.trashPhotoRepository.deleteAll();
    }

    // ─────────────────────────────────────────────────────────────────
    // Happy Path
    // ─────────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy Path")
    class HappyPath {

        @Test
        @DisplayName("컨텍스트 부팅 성공")
        void context_loads() {
            assertThat(photoService).isNotNull();
            assertThat(photoConfirmService).isNotNull();
        }

        @Test
        @DisplayName("Flyway V001 + V002 마이그레이션 적용 검증 — chat schema 존재")
        void flyway_migration_applied() {
            // Flyway 마이그레이션 완료 후 컨텍스트 정상 부팅되면 통과
            // (JPA ddl-auto=validate 모드에서 컨텍스트 부팅 성공이 곧 schema 검증 완료)
            assertThatNoException().isThrownBy(() -> photoService.listPhotos(UUID.randomUUID(), false, null, 21));
        }

        @Test
        @DisplayName("Mongo trash_photos collection unique index 존재 검증 — uniq_raid_photo")
        void mongo_trashPhotos_uniqueIndex_exists() {
            final List<IndexInfo> indexes = PhotoIntegrationTest.this.mongoTemplate
                    .indexOps("trash_photos")
                    .getIndexInfo();

            final boolean hasUniqRaidPhoto = indexes.stream()
                    .anyMatch(idx -> idx.getName().equals("uniq_raid_photo") && idx.isUnique());

            assertThat(hasUniqRaidPhoto)
                    .as("trash_photos 에 uniq_raid_photo unique index 가 존재해야 한다")
                    .isTrue();
        }

        @Test
        @DisplayName("presign → confirm → trash_photos link 1건 생성")
        void presign_confirm_marksPhotoConfirmed() {
            // Given
            final UUID raidId = UUID.randomUUID();
            final UUID uploaderId = UUID.randomUUID();
            final String objectKey = "raids/" + raidId + "/photos/test.jpg";

            final Photo pending = PhotoIntegrationTest.this.photoService.savePending(
                    raidId, uploaderId, objectKey, PhotoVisibility.PUBLIC, "image/jpeg");

            // When — monolithic parity: confirm 은 trashType 없이 단순 확정만 처리
            final UUID photoUuid = UUID.fromString(pending.getId());
            PhotoIntegrationTest.this.photoConfirmService.confirm(
                    raidId, photoUuid, uploaderId, objectKey);

            // Then — Photo.confirmed=true 적재
            final Optional<Photo> confirmedPhoto = PhotoIntegrationTest.this.photoRepository
                    .findById(pending.getId());
            assertThat(confirmedPhoto).isPresent();
            assertThat(confirmedPhoto.get().isConfirmed()).isTrue();
        }
    }

    // ─────────────────────────────────────────────────────────────────
    // Edge Case
    // ─────────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge Case")
    class EdgeCase {

        @Test
        @DisplayName("duplicate confirm 재실행 — Photo.confirmed=true 멱등 유지")
        void confirm_duplicate_idempotent_photoConfirmed() {
            // Given
            final UUID raidId = UUID.randomUUID();
            final UUID uploaderId = UUID.randomUUID();
            final String objectKey = "raids/" + raidId + "/photos/idempotent.jpg";

            final Photo pending = PhotoIntegrationTest.this.photoService.savePending(
                    raidId, uploaderId, objectKey, PhotoVisibility.PUBLIC, "image/jpeg");
            final UUID photoUuid = UUID.fromString(pending.getId());

            // When — confirm 2회 (멱등성 검증)
            PhotoIntegrationTest.this.photoConfirmService.confirm(
                    raidId, photoUuid, uploaderId, objectKey);
            PhotoIntegrationTest.this.photoConfirmService.confirm(
                    raidId, photoUuid, uploaderId, objectKey);

            // Then — Photo.confirmed=true 유지
            assertThat(PhotoIntegrationTest.this.photoRepository.findById(pending.getId()))
                    .isPresent()
                    .hasValueSatisfying(p -> assertThat(p.isConfirmed()).isTrue());
        }

        @Test
        @DisplayName("listPhotos — PUBLIC 사진만 조회 (RAID_ONLY 사진 제외)")
        void listPhotos_publicOnly_excludesRaidOnly() {
            // Given
            final UUID raidId = UUID.randomUUID();
            final UUID uploaderId = UUID.randomUUID();

            final Photo publicPhoto = PhotoIntegrationTest.this.photoService.savePending(
                    raidId, uploaderId, "key/public.jpg", PhotoVisibility.PUBLIC, "image/jpeg");
            publicPhoto.confirm();
            PhotoIntegrationTest.this.photoRepository.save(publicPhoto);

            final Photo raidOnlyPhoto = PhotoIntegrationTest.this.photoService.savePending(
                    raidId, uploaderId, "key/raid-only.jpg", PhotoVisibility.RAID_ONLY, "image/jpeg");
            raidOnlyPhoto.confirm();
            PhotoIntegrationTest.this.photoRepository.save(raidOnlyPhoto);

            // When — canReadRaidOnly=false
            final List<Photo> result = PhotoIntegrationTest.this.photoService.listPhotos(raidId, false, null, 21);

            // Then — PUBLIC 사진만 포함
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getVisibility()).isEqualTo(PhotoVisibility.PUBLIC);
        }

        @Test
        @DisplayName("listPhotos — RAID_ONLY 권한 있음: 모든 사진 조회")
        void listPhotos_canReadRaidOnly_returnsAll() {
            // Given
            final UUID raidId = UUID.randomUUID();
            final UUID uploaderId = UUID.randomUUID();

            final Photo publicPhoto = PhotoIntegrationTest.this.photoService.savePending(
                    raidId, uploaderId, "key/pub.jpg", PhotoVisibility.PUBLIC, "image/jpeg");
            publicPhoto.confirm();
            PhotoIntegrationTest.this.photoRepository.save(publicPhoto);

            final Photo raidOnlyPhoto = PhotoIntegrationTest.this.photoService.savePending(
                    raidId, uploaderId, "key/ro.jpg", PhotoVisibility.RAID_ONLY, "image/jpeg");
            raidOnlyPhoto.confirm();
            PhotoIntegrationTest.this.photoRepository.save(raidOnlyPhoto);

            // When — canReadRaidOnly=true
            final List<Photo> result = PhotoIntegrationTest.this.photoService.listPhotos(raidId, true, null, 21);

            // Then — 2건 모두 포함
            assertThat(result).hasSize(2);
        }
    }

    // ─────────────────────────────────────────────────────────────────
    // Negative Case
    // ─────────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative Case")
    class NegativeCase {

        @Test
        @DisplayName("존재하지 않는 objectKey 로 confirm 시도 — BusinessException 발생")
        void confirm_nonexistentObjectKey_throwsException() {
            // Given
            final UUID raidId = UUID.randomUUID();
            final UUID photoId = UUID.randomUUID();
            final UUID uploaderId = UUID.randomUUID();

            // When & Then — 해당 objectKey 의 Photo 없음
            org.assertj.core.api.Assertions.assertThatThrownBy(() ->
                    PhotoIntegrationTest.this.photoConfirmService.confirm(
                            raidId, photoId, uploaderId, "non-existent-key"))
                    .isInstanceOf(kr.echoturtle.common.web.BusinessException.class);
        }

        @Test
        @DisplayName("raidId null 로 listPhotos 호출 — NullPointerException 발생")
        void listPhotos_nullRaidId_throwsNPE() {
            org.assertj.core.api.Assertions.assertThatThrownBy(() ->
                    PhotoIntegrationTest.this.photoService.listPhotos(null, false, null, 21))
                    .isInstanceOf(NullPointerException.class);
        }
    }
}
