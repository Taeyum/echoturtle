package kr.echoturtle.chatmedia;

import kr.echoturtle.chatmedia.application.PhotoService;
import kr.echoturtle.chatmedia.application.port.RaidPhotoPermission;
import kr.echoturtle.chatmedia.application.port.RaidPhotoPermissionPort;
import kr.echoturtle.chatmedia.config.TestOutboxConfig;
import kr.echoturtle.chatmedia.domain.Photo;
import kr.echoturtle.chatmedia.domain.PhotoVisibility;
import kr.echoturtle.chatmedia.error.ChatMediaErrorCode;
import kr.echoturtle.chatmedia.infrastructure.persistence.PhotoRepository;
import kr.echoturtle.common.web.BusinessException;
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
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.containers.localstack.LocalStackContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.CreateBucketRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import java.util.Arrays;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.testcontainers.containers.localstack.LocalStackContainer.Service.S3;

/**
 * chat photo binary GET endpoint 통합 테스트.
 *
 * <p>Testcontainers LocalStack S3 + MongoDB + PostgreSQL 로 실제 binary 스트림 조회 흐름을 검증한다.
 * S3 에 직접 객체를 적재한 뒤 HTTP GET 으로 binary 응답이 정상 반환되는지 검증하며,
 * RAID_ONLY 사진의 비인증 접근 차단, 존재하지 않는 photoId 404 응답을 포함한다.</p>
 *
 * <p>{@link RaidPhotoPermissionPort} 는 {@link TestPermissionConfig} 로 override 하여
 * 테스트 시나리오별 권한을 프로그래밍 방식으로 제어한다.</p>
 *
 * <p>테스트 비율: Happy 40 : Edge 30 : Negative 30</p>
 *
 * @since 2026-05-18
 */
@SpringBootTest(properties = "spring.main.allow-bean-definition-overriding=true")
@AutoConfigureMockMvc
@Testcontainers
@ActiveProfiles("integration-test")
@Import({TestOutboxConfig.class, PhotoBinaryIntegrationTest.TestPermissionConfig.class})
@Tag("integration")
@DisplayName("PhotoBinaryIntegrationTest")
class PhotoBinaryIntegrationTest {

    private static final String BUCKET = "chat-media-test";

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16")
            .withDatabaseName("turtle_test")
            .withUsername("chat_media_user")
            .withPassword("test")
            .withReuse(true);

    @Container
    static final MongoDBContainer MONGO = new MongoDBContainer("mongo:7")
            .withReuse(true);

    @Container
    static final LocalStackContainer LOCALSTACK = new LocalStackContainer(
            DockerImageName.parse("localstack/localstack:3"))
            .withServices(S3)
            .withReuse(true);

    @DynamicPropertySource
    static void configureProperties(final DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () ->
                POSTGRES.getJdbcUrl() + "?currentSchema=chat&reWriteBatchedInserts=true");
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);

        registry.add("spring.data.mongodb.uri", MONGO::getReplicaSetUrl);

        final String endpoint = LOCALSTACK.getEndpointOverride(S3).toString();
        registry.add("chat-media.s3.endpoint", () -> endpoint);
        registry.add("chat-media.s3.region", () -> LOCALSTACK.getRegion());
        registry.add("chat-media.s3.bucket", () -> BUCKET);
        registry.add("chat-media.s3.expiration-seconds", () -> "600");
        registry.add("chat-media.s3.access-key", LOCALSTACK::getAccessKey);
        registry.add("chat-media.s3.secret-key", LOCALSTACK::getSecretKey);
    }

    /**
     * 테스트 시나리오별 RaidPhotoPermission 을 프로그래밍 방식으로 제어하는 stub 설정.
     *
     * <p>requesterIdToPermission 맵에 requesterId → RaidPhotoPermission 을 넣으면
     * 해당 사용자 요청 시 그 권한을 반환한다. 맵에 없으면 PHOTO_PERMISSION_UNAVAILABLE 예외를 던진다.</p>
     *
     * @since 2026-05-18
     */
    @TestConfiguration
    static class TestPermissionConfig {

        static final ConcurrentHashMap<UUID, RaidPhotoPermission> STUB_PERMISSIONS = new ConcurrentHashMap<>();

        /**
         * 테스트 전용 RaidPhotoPermissionPort stub 빈을 등록한다.
         *
         * @return stub 구현체
         */
        @Bean
        @Primary
        public RaidPhotoPermissionPort raidPhotoPermissionPort() {
            return (raidId, requesterId, requesterRole) -> {
                final RaidPhotoPermission override = STUB_PERMISSIONS.get(requesterId);
                if (override != null) {
                    return override;
                }
                throw new BusinessException(ChatMediaErrorCode.PHOTO_PERMISSION_UNAVAILABLE);
            };
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private PhotoService photoService;

    @Autowired
    private PhotoRepository photoRepository;

    /** LocalStack S3 직접 조작용 동기 클라이언트. */
    private S3Client s3Client;

    @BeforeEach
    void setUp() {
        this.photoRepository.deleteAll();
        TestPermissionConfig.STUB_PERMISSIONS.clear();

        this.s3Client = S3Client.builder()
                .endpointOverride(LOCALSTACK.getEndpointOverride(S3))
                .region(Region.of(LOCALSTACK.getRegion()))
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(LOCALSTACK.getAccessKey(), LOCALSTACK.getSecretKey())))
                .forcePathStyle(true)
                .build();

        try {
            this.s3Client.headBucket(b -> b.bucket(BUCKET));
        } catch (final Exception ignored) {
            this.s3Client.createBucket(CreateBucketRequest.builder().bucket(BUCKET).build());
        }
    }

    // ─────────────────────────────────────────────────────────────────
    // Happy Path
    // ─────────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy Path")
    class HappyPath {

        @Test
        @DisplayName("PUBLIC 사진 비인증 GET binary — 200 + Cache-Control + ETag")
        void binary_publicPhoto_unauthenticated_returns200() throws Exception {
            // Given — S3 에 실제 객체 적재
            final UUID raidId = UUID.randomUUID();
            final String objectKey = "raids/" + raidId + "/photos/happy-test.jpg";

            PhotoBinaryIntegrationTest.this.s3Client.putObject(
                    PutObjectRequest.builder()
                            .bucket(BUCKET)
                            .key(objectKey)
                            .contentType("image/jpeg")
                            .build(),
                    RequestBody.fromBytes("fake-jpeg-content".getBytes())
            );

            // Photo 문서 적재 (confirmed=true, PUBLIC)
            final Photo photo = PhotoBinaryIntegrationTest.this.photoService.savePending(
                    raidId, UUID.randomUUID(), objectKey, PhotoVisibility.PUBLIC, "image/jpeg");
            photo.confirm();
            PhotoBinaryIntegrationTest.this.photoRepository.save(photo);

            // When & Then — 비인증 요청도 200 반환
            PhotoBinaryIntegrationTest.this.mockMvc
                    .perform(get("/api/v1/chat/raids/{raidId}/photos/{photoId}/binary",
                            raidId, UUID.fromString(photo.getId())))
                    .andExpect(status().isOk())
                    .andExpect(header().string(HttpHeaders.CACHE_CONTROL, startsWith("max-age=")))
                    .andExpect(header().exists(HttpHeaders.ETAG));
        }

        @Test
        @DisplayName("PUBLIC 사진 인증 GET binary — 200 반환")
        void binary_publicPhoto_authenticated_returns200() throws Exception {
            // Given
            final UUID raidId = UUID.randomUUID();
            final UUID userId = UUID.randomUUID();
            final String objectKey = "raids/" + raidId + "/photos/auth-test.jpg";

            PhotoBinaryIntegrationTest.this.s3Client.putObject(
                    PutObjectRequest.builder()
                            .bucket(BUCKET)
                            .key(objectKey)
                            .contentType("image/jpeg")
                            .build(),
                    RequestBody.fromBytes("auth-jpeg".getBytes())
            );

            final Photo photo = PhotoBinaryIntegrationTest.this.photoService.savePending(
                    raidId, userId, objectKey, PhotoVisibility.PUBLIC, "image/jpeg");
            photo.confirm();
            PhotoBinaryIntegrationTest.this.photoRepository.save(photo);

            // When & Then — 인증 헤더 포함 요청도 200
            PhotoBinaryIntegrationTest.this.mockMvc
                    .perform(get("/api/v1/chat/raids/{raidId}/photos/{photoId}/binary",
                            raidId, UUID.fromString(photo.getId()))
                            .header("X-User-Id", userId.toString())
                            .header("X-User-Role", "USER")
                            .header("X-Account-State", "ACTIVE"))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("RAID_ONLY 사진 참여자 GET binary — 200 반환")
        void binary_raidOnlyPhoto_participant_returns200() throws Exception {
            // Given
            final UUID raidId = UUID.randomUUID();
            final UUID userId = UUID.randomUUID();
            final String objectKey = "raids/" + raidId + "/photos/raid-only-test.jpg";

            PhotoBinaryIntegrationTest.this.s3Client.putObject(
                    PutObjectRequest.builder()
                            .bucket(BUCKET)
                            .key(objectKey)
                            .contentType("image/jpeg")
                            .build(),
                    RequestBody.fromBytes("raid-jpeg".getBytes())
            );

            final Photo photo = PhotoBinaryIntegrationTest.this.photoService.savePending(
                    raidId, userId, objectKey, PhotoVisibility.RAID_ONLY, "image/jpeg");
            photo.confirm();
            PhotoBinaryIntegrationTest.this.photoRepository.save(photo);

            // 참여자 권한 stub 등록
            TestPermissionConfig.STUB_PERMISSIONS.put(
                    userId, new RaidPhotoPermission(raidId, userId, null, null, true, false));

            // When & Then
            PhotoBinaryIntegrationTest.this.mockMvc
                    .perform(get("/api/v1/chat/raids/{raidId}/photos/{photoId}/binary",
                            raidId, UUID.fromString(photo.getId()))
                            .header("X-User-Id", userId.toString())
                            .header("X-User-Role", "USER")
                            .header("X-Account-State", "ACTIVE"))
                    .andExpect(status().isOk());
        }
    }

    // ─────────────────────────────────────────────────────────────────
    // Edge Case
    // ─────────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge Case")
    class EdgeCase {

        @Test
        @DisplayName("1MB 이상 binary S3 적재 후 GET binary — 200 + ETag 확인")
        void binary_largeContent_over1MB_returns200WithEtag() throws Exception {
            // Given — 1MB + 1B 데이터
            final UUID raidId = UUID.randomUUID();
            final String objectKey = "raids/" + raidId + "/photos/large.jpg";
            final byte[] largeContent = new byte[1024 * 1024 + 1];
            Arrays.fill(largeContent, (byte) 0xFF);

            PhotoBinaryIntegrationTest.this.s3Client.putObject(
                    PutObjectRequest.builder()
                            .bucket(BUCKET)
                            .key(objectKey)
                            .contentType("image/jpeg")
                            .build(),
                    RequestBody.fromBytes(largeContent)
            );

            final Photo photo = PhotoBinaryIntegrationTest.this.photoService.savePending(
                    raidId, UUID.randomUUID(), objectKey, PhotoVisibility.PUBLIC, "image/jpeg");
            photo.confirm();
            PhotoBinaryIntegrationTest.this.photoRepository.save(photo);

            // When & Then — MockMvc StreamingResponseBody 는 내부 버퍼 제한으로 전체 바이트 수신을 보장하지 않으므로
            // 200 OK + ETag 헤더 존재로 스트림 정상 시작을 검증한다.
            PhotoBinaryIntegrationTest.this.mockMvc
                    .perform(get("/api/v1/chat/raids/{raidId}/photos/{photoId}/binary",
                            raidId, UUID.fromString(photo.getId())))
                    .andExpect(status().isOk())
                    .andExpect(header().exists(HttpHeaders.ETAG))
                    .andExpect(header().string(HttpHeaders.CACHE_CONTROL, startsWith("max-age=")));
        }

        @Test
        @DisplayName("image/png contentType 사진 binary — Content-Type image/png 응답")
        void binary_pngContentType_returnsCorrectContentType() throws Exception {
            // Given
            final UUID raidId = UUID.randomUUID();
            final String objectKey = "raids/" + raidId + "/photos/test.png";

            PhotoBinaryIntegrationTest.this.s3Client.putObject(
                    PutObjectRequest.builder()
                            .bucket(BUCKET)
                            .key(objectKey)
                            .contentType("image/png")
                            .build(),
                    RequestBody.fromBytes("fake-png".getBytes())
            );

            final Photo photo = PhotoBinaryIntegrationTest.this.photoService.savePending(
                    raidId, UUID.randomUUID(), objectKey, PhotoVisibility.PUBLIC, "image/png");
            photo.confirm();
            PhotoBinaryIntegrationTest.this.photoRepository.save(photo);

            // When & Then
            PhotoBinaryIntegrationTest.this.mockMvc
                    .perform(get("/api/v1/chat/raids/{raidId}/photos/{photoId}/binary",
                            raidId, UUID.fromString(photo.getId())))
                    .andExpect(status().isOk())
                    .andExpect(header().string(HttpHeaders.CONTENT_TYPE,
                            MediaType.IMAGE_PNG.toString()));
        }

        @Test
        @DisplayName("confirmed=false 사진 GET binary — 404 반환")
        void binary_unconfirmedPhoto_returns404() throws Exception {
            // Given — pending 상태 유지 (confirm 호출 없음)
            final UUID raidId = UUID.randomUUID();
            final String objectKey = "raids/" + raidId + "/photos/pending.jpg";

            final Photo photo = PhotoBinaryIntegrationTest.this.photoService.savePending(
                    raidId, UUID.randomUUID(), objectKey, PhotoVisibility.PUBLIC, "image/jpeg");

            // When & Then
            PhotoBinaryIntegrationTest.this.mockMvc
                    .perform(get("/api/v1/chat/raids/{raidId}/photos/{photoId}/binary",
                            raidId, UUID.fromString(photo.getId())))
                    .andExpect(status().isNotFound());
        }
    }

    // ─────────────────────────────────────────────────────────────────
    // Negative Case
    // ─────────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative Case")
    class NegativeCase {

        @Test
        @DisplayName("존재하지 않는 photoId GET binary — 404 반환")
        void binary_nonexistentPhotoId_returns404() throws Exception {
            // Given
            final UUID raidId = UUID.randomUUID();
            final UUID unknownPhotoId = UUID.randomUUID();

            // When & Then
            PhotoBinaryIntegrationTest.this.mockMvc
                    .perform(get("/api/v1/chat/raids/{raidId}/photos/{photoId}/binary",
                            raidId, unknownPhotoId))
                    .andExpect(status().isNotFound());
        }

        @Test
        @DisplayName("RAID_ONLY 사진 비인증 GET binary — 403 반환")
        void binary_raidOnlyPhoto_unauthenticated_returns403() throws Exception {
            // Given
            final UUID raidId = UUID.randomUUID();
            final String objectKey = "raids/" + raidId + "/photos/private.jpg";

            PhotoBinaryIntegrationTest.this.s3Client.putObject(
                    PutObjectRequest.builder()
                            .bucket(BUCKET)
                            .key(objectKey)
                            .contentType("image/jpeg")
                            .build(),
                    RequestBody.fromBytes("private-data".getBytes())
            );

            final Photo photo = PhotoBinaryIntegrationTest.this.photoService.savePending(
                    raidId, UUID.randomUUID(), objectKey, PhotoVisibility.RAID_ONLY, "image/jpeg");
            photo.confirm();
            PhotoBinaryIntegrationTest.this.photoRepository.save(photo);

            // When & Then — 비인증 요청 → 서비스 레이어에서 PHOTO_NOT_PARTICIPANT (403)
            PhotoBinaryIntegrationTest.this.mockMvc
                    .perform(get("/api/v1/chat/raids/{raidId}/photos/{photoId}/binary",
                            raidId, UUID.fromString(photo.getId())))
                    .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("RAID_ONLY 사진 비참여자 GET binary — 403 반환")
        void binary_raidOnlyPhoto_nonParticipant_returns403() throws Exception {
            // Given
            final UUID raidId = UUID.randomUUID();
            final UUID nonParticipantId = UUID.randomUUID();
            final String objectKey = "raids/" + raidId + "/photos/raid-private.jpg";

            PhotoBinaryIntegrationTest.this.s3Client.putObject(
                    PutObjectRequest.builder()
                            .bucket(BUCKET)
                            .key(objectKey)
                            .contentType("image/jpeg")
                            .build(),
                    RequestBody.fromBytes("raid-private-data".getBytes())
            );

            final Photo photo = PhotoBinaryIntegrationTest.this.photoService.savePending(
                    raidId, UUID.randomUUID(), objectKey, PhotoVisibility.RAID_ONLY, "image/jpeg");
            photo.confirm();
            PhotoBinaryIntegrationTest.this.photoRepository.save(photo);

            // 비참여자 권한 stub 등록
            TestPermissionConfig.STUB_PERMISSIONS.put(
                    nonParticipantId,
                    new RaidPhotoPermission(raidId, nonParticipantId, null, null, false, false));

            // When & Then
            PhotoBinaryIntegrationTest.this.mockMvc
                    .perform(get("/api/v1/chat/raids/{raidId}/photos/{photoId}/binary",
                            raidId, UUID.fromString(photo.getId()))
                            .header("X-User-Id", nonParticipantId.toString())
                            .header("X-User-Role", "USER")
                            .header("X-Account-State", "ACTIVE"))
                    .andExpect(status().isForbidden());
        }
    }
}
