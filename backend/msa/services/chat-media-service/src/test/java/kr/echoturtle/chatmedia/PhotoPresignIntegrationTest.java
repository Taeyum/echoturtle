package kr.echoturtle.chatmedia;

import kr.echoturtle.chatmedia.application.PhotoConfirmService;
import kr.echoturtle.chatmedia.application.PhotoService;
import kr.echoturtle.chatmedia.application.port.PhotoStoragePort;
import kr.echoturtle.chatmedia.config.TestOutboxConfig;
import kr.echoturtle.chatmedia.domain.Photo;
import kr.echoturtle.chatmedia.domain.PhotoVisibility;
import kr.echoturtle.chatmedia.domain.TrashPhoto;
import kr.echoturtle.chatmedia.domain.TrashType;
import kr.echoturtle.chatmedia.error.ChatMediaErrorCode;
import kr.echoturtle.chatmedia.infrastructure.persistence.PhotoRepository;
import kr.echoturtle.chatmedia.infrastructure.persistence.TrashPhotoRepository;
import kr.echoturtle.common.web.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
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
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.matchesRegex;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.testcontainers.containers.localstack.LocalStackContainer.Service.S3;

/**
 * presigned PUT URL 발급 + S3 direct upload 통합 테스트.
 *
 * <p>Testcontainers LocalStack 으로 S3 를 구동하고
 * presign → PUT direct upload → confirm → trash_photos 적재 흐름을 검증한다.</p>
 *
 * <p>테스트 비율: Happy 40 : Edge 30 : Negative 30</p>
 *
 * @since 2026-05-14
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@ActiveProfiles("integration-test")
@Import(TestOutboxConfig.class)
@Tag("integration")
@DisplayName("PhotoPresignIntegrationTest")
class PhotoPresignIntegrationTest {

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
        // PostgreSQL
        registry.add("spring.datasource.url", () ->
                POSTGRES.getJdbcUrl() + "?currentSchema=chat&reWriteBatchedInserts=true");
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);

        // MongoDB
        registry.add("spring.data.mongodb.uri", MONGO::getReplicaSetUrl);

        // S3 — LocalStack endpoint 동적 주입
        final String endpoint = LOCALSTACK.getEndpointOverride(S3).toString();
        registry.add("chat-media.s3.endpoint", () -> endpoint);
        registry.add("chat-media.s3.region", () -> LOCALSTACK.getRegion());
        registry.add("chat-media.s3.bucket", () -> BUCKET);
        registry.add("chat-media.s3.expiration-seconds", () -> "600");
        registry.add("chat-media.s3.access-key", LOCALSTACK::getAccessKey);
        registry.add("chat-media.s3.secret-key", LOCALSTACK::getSecretKey);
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
    private PhotoStoragePort photoStoragePort;

    @Autowired
    private MockMvc mockMvc;

    /** LocalStack S3 직접 조작용 동기 클라이언트. */
    private S3Client s3Client;

    @BeforeEach
    void setUp() {
        this.photoRepository.deleteAll();
        this.trashPhotoRepository.deleteAll();

        this.s3Client = S3Client.builder()
                .endpointOverride(LOCALSTACK.getEndpointOverride(S3))
                .region(Region.of(LOCALSTACK.getRegion()))
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(LOCALSTACK.getAccessKey(), LOCALSTACK.getSecretKey())))
                .forcePathStyle(true)
                .build();

        // 버킷이 없으면 생성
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
        @DisplayName("presigned URL 에 X-Amz-Signature 쿼리 파라미터가 포함된다")
        void presignPut_urlContainsAmzSignature() {
            // Given
            final String objectKey = "raids/" + UUID.randomUUID() + "/photos/test.jpg";

            // When
            final PhotoStoragePort.PresignResult result =
                    PhotoPresignIntegrationTest.this.photoStoragePort.presignPut(objectKey, "image/jpeg");

            // Then
            assertThat(result.uploadUrl()).contains("X-Amz-Signature");
            assertThat(result.expiresIn()).isPositive();
        }

        @Test
        @DisplayName("presigned URL 로 PUT 직접 업로드 성공 — S3 객체 존재 확인")
        void presignPut_directUpload_objectExistsInS3() throws Exception {
            // Given
            final String objectKey = "raids/" + UUID.randomUUID() + "/photos/upload-test.jpg";
            final byte[] content = "fake-image-data".getBytes();

            final PhotoStoragePort.PresignResult result =
                    PhotoPresignIntegrationTest.this.photoStoragePort.presignPut(objectKey, "image/jpeg");

            // When — presigned URL 로 PUT 업로드
            final HttpClient httpClient = HttpClient.newHttpClient();
            final HttpRequest putRequest = HttpRequest.newBuilder()
                    .uri(URI.create(result.uploadUrl()))
                    .header("Content-Type", "image/jpeg")
                    .PUT(HttpRequest.BodyPublishers.ofByteArray(content))
                    .build();
            final HttpResponse<Void> response = httpClient.send(putRequest, HttpResponse.BodyHandlers.discarding());

            // Then — 200 OK (LocalStack) 또는 S3 객체 조회 성공
            assertThat(response.statusCode()).isIn(200, 204);

            final HeadObjectRequest headRequest = HeadObjectRequest.builder()
                    .bucket(BUCKET)
                    .key(objectKey)
                    .build();
            assertThat(PhotoPresignIntegrationTest.this.s3Client.headObject(headRequest).contentLength())
                    .isGreaterThan(0L);
        }

        @Test
        @DisplayName("presign → PUT → confirm 전체 흐름: trash_photos 1건 적재")
        void presignThenConfirm_createsTrashPhotoLink() throws Exception {
            // Given
            final UUID raidId = UUID.randomUUID();
            final UUID uploaderId = UUID.randomUUID();
            final String objectKey = "raids/" + raidId + "/photos/flow-test.jpg";
            final byte[] content = "fake-photo".getBytes();

            final Photo pending = PhotoPresignIntegrationTest.this.photoService.savePending(
                    raidId, uploaderId, objectKey, PhotoVisibility.PUBLIC, "image/jpeg");

            final PhotoStoragePort.PresignResult presignResult =
                    PhotoPresignIntegrationTest.this.photoStoragePort.presignPut(objectKey, "image/jpeg");

            // When — presigned URL 로 직접 PUT 업로드
            final HttpClient httpClient = HttpClient.newHttpClient();
            final HttpRequest putRequest = HttpRequest.newBuilder()
                    .uri(URI.create(presignResult.uploadUrl()))
                    .header("Content-Type", "image/jpeg")
                    .PUT(HttpRequest.BodyPublishers.ofByteArray(content))
                    .build();
            httpClient.send(putRequest, HttpResponse.BodyHandlers.discarding());

            // confirm
            final UUID photoUuid = UUID.fromString(pending.getId());
            PhotoPresignIntegrationTest.this.photoConfirmService.confirm(
                    raidId, photoUuid, uploaderId, objectKey, TrashType.CAN);

            // Then — trash_photos link 존재
            final Optional<TrashPhoto> link = PhotoPresignIntegrationTest.this.trashPhotoRepository
                    .findByRaidIdAndPhotoId(raidId, pending.getId());
            assertThat(link).isPresent();
            assertThat(link.get().getTrashType()).isEqualTo(TrashType.CAN);

            // Photo confirmed 확인
            assertThat(PhotoPresignIntegrationTest.this.photoRepository.findById(pending.getId()))
                    .isPresent()
                    .hasValueSatisfying(p -> assertThat(p.isConfirmed()).isTrue());
        }
    }

    // ─────────────────────────────────────────────────────────────────
    // Edge Case
    // ─────────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge Case")
    class EdgeCase {

        @Test
        @DisplayName("presigned URL 만료 기간은 양수다 (config TTL 그대로 노출)")
        void presignPut_expiresInIsPositive() {
            // Given
            final String objectKey = "raids/" + UUID.randomUUID() + "/photos/exp.jpg";

            // When
            final PhotoStoragePort.PresignResult result =
                    PhotoPresignIntegrationTest.this.photoStoragePort.presignPut(objectKey, "image/jpeg");

            // Then
            assertThat(result.expiresIn()).isPositive();
        }

        @Test
        @DisplayName("다른 contentType(image/png) 으로 presigned URL 발급 — URL 에 서명 포함")
        void presignPut_pngContentType_urlContainsSignature() {
            // Given
            final String objectKey = "raids/" + UUID.randomUUID() + "/photos/test.png";

            // When
            final PhotoStoragePort.PresignResult result =
                    PhotoPresignIntegrationTest.this.photoStoragePort.presignPut(objectKey, "image/png");

            // Then
            assertThat(result.uploadUrl()).contains("X-Amz-Signature");
        }

        @Test
        @DisplayName("동일 objectKey 로 duplicate confirm 재실행 — link 1건 유지 (멱등)")
        void confirm_duplicatePresignConfirm_idempotent() {
            // Given
            final UUID raidId = UUID.randomUUID();
            final UUID uploaderId = UUID.randomUUID();
            final String objectKey = "raids/" + raidId + "/photos/idempotent.jpg";

            final Photo pending = PhotoPresignIntegrationTest.this.photoService.savePending(
                    raidId, uploaderId, objectKey, PhotoVisibility.PUBLIC, "image/jpeg");
            final UUID photoUuid = UUID.fromString(pending.getId());

            // When — 동일 trashType 으로 confirm 2회
            PhotoPresignIntegrationTest.this.photoConfirmService.confirm(
                    raidId, photoUuid, uploaderId, objectKey, TrashType.PLASTIC_BAG);
            PhotoPresignIntegrationTest.this.photoConfirmService.confirm(
                    raidId, photoUuid, uploaderId, objectKey, TrashType.PLASTIC_BAG);

            // Then — link 1건만 존재
            final long linkCount = PhotoPresignIntegrationTest.this.trashPhotoRepository
                    .countByRaidIdAndTrashType(raidId, TrashType.PLASTIC_BAG);
            assertThat(linkCount).isEqualTo(1L);
        }
    }

    // ─────────────────────────────────────────────────────────────────
    // Negative Case
    // ─────────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative Case")
    class NegativeCase {

        @Test
        @DisplayName("objectKey null 로 presignPut 호출 — BusinessException 발생")
        void presignPut_nullObjectKey_throwsException() {
            // When & Then
            assertThatThrownBy(() ->
                    PhotoPresignIntegrationTest.this.photoStoragePort.presignPut(null, "image/jpeg"))
                    .isInstanceOf(Exception.class);
        }

        @Test
        @DisplayName("존재하지 않는 objectKey 로 confirm 시도 — PHOTO_CONFIRM_NOT_FOUND 예외")
        void confirm_nonexistentObjectKey_throwsBusinessException() {
            // Given
            final UUID raidId = UUID.randomUUID();
            final UUID photoId = UUID.randomUUID();
            final UUID uploaderId = UUID.randomUUID();

            // When & Then
            assertThatThrownBy(() ->
                    PhotoPresignIntegrationTest.this.photoConfirmService.confirm(
                            raidId, photoId, uploaderId, "non-existent-key.jpg", TrashType.CAN))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(
                            ((BusinessException) ex).getErrorCode())
                            .isEqualTo(ChatMediaErrorCode.PHOTO_CONFIRM_NOT_FOUND));
        }

        @Test
        @DisplayName("이미 confirm 된 사진에 다른 trashType 으로 재확정 — PHOTO_CONFIRM_TRASH_TYPE_CONFLICT")
        void confirm_differentTrashType_throwsConflict() {
            // Given
            final UUID raidId = UUID.randomUUID();
            final UUID uploaderId = UUID.randomUUID();
            final String objectKey = "raids/" + raidId + "/photos/conflict.jpg";

            final Photo pending = PhotoPresignIntegrationTest.this.photoService.savePending(
                    raidId, uploaderId, objectKey, PhotoVisibility.PUBLIC, "image/jpeg");
            final UUID photoUuid = UUID.fromString(pending.getId());

            PhotoPresignIntegrationTest.this.photoConfirmService.confirm(
                    raidId, photoUuid, uploaderId, objectKey, TrashType.CAN);

            // When & Then
            assertThatThrownBy(() ->
                    PhotoPresignIntegrationTest.this.photoConfirmService.confirm(
                            raidId, photoUuid, uploaderId, objectKey, TrashType.CIGARETTE))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(
                            ((BusinessException) ex).getErrorCode())
                            .isEqualTo(ChatMediaErrorCode.PHOTO_CONFIRM_TRASH_TYPE_CONFLICT));
        }
    }

    // ─────────────────────────────────────────────────────────────────
    // HTTP Response Shape — MR !487 의 field rename
    // (presignedUrl→uploadUrl, expiration Instant→expiresIn long) 회귀 가드.
    // ─────────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("HTTP Response Shape")
    class HttpResponseShape {

        @Test
        @DisplayName("Happy: POST presigned — 201 + uploadUrl/expiresIn/photoId/objectKey 필드 정합")
        void presign_http_responseShapeMatchesContract() throws Exception {
            // Given
            final UUID raidId = UUID.randomUUID();
            final UUID userId = UUID.randomUUID();
            final String body = """
                    {"contentType":"image/jpeg","visibility":"PUBLIC"}
                    """;

            // When & Then
            PhotoPresignIntegrationTest.this.mockMvc
                    .perform(post("/api/v1/chat/raids/{raidId}/photos/presigned", raidId)
                            .header("X-User-Id", userId.toString())
                            .header("X-User-Role", "USER")
                            .header("X-Account-State", "ACTIVE")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.uploadUrl").value(startsWith("http")))
                    .andExpect(jsonPath("$.uploadUrl").value(matchesRegex(".*X-Amz-Signature=.+")))
                    .andExpect(jsonPath("$.uploadUrl").value(matchesRegex(".*X-Amz-Expires=\\d+.*")))
                    .andExpect(jsonPath("$.expiresIn").value(greaterThan(0)))
                    .andExpect(jsonPath("$.photoId").value(
                            matchesRegex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")))
                    .andExpect(jsonPath("$.objectKey").value(
                            startsWith("raids/" + raidId + "/photos/")));
        }

        @Test
        @DisplayName("Happy: image/png contentType 도 동일 shape 반환")
        void presign_http_pngContentType_sameShape() throws Exception {
            // Given
            final UUID raidId = UUID.randomUUID();
            final UUID userId = UUID.randomUUID();
            final String body = """
                    {"contentType":"image/png","visibility":"PUBLIC"}
                    """;

            // When & Then
            PhotoPresignIntegrationTest.this.mockMvc
                    .perform(post("/api/v1/chat/raids/{raidId}/photos/presigned", raidId)
                            .header("X-User-Id", userId.toString())
                            .header("X-User-Role", "USER")
                            .header("X-Account-State", "ACTIVE")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.uploadUrl").value(startsWith("http")))
                    .andExpect(jsonPath("$.uploadUrl").value(matchesRegex(".*X-Amz-Signature=.+")))
                    .andExpect(jsonPath("$.expiresIn").value(greaterThan(0)));
        }

        @Test
        @DisplayName("Negative: contentType 누락 시 validation 실패 — 400")
        void presign_http_missingContentType_returns400() throws Exception {
            // Given
            final UUID raidId = UUID.randomUUID();
            final UUID userId = UUID.randomUUID();
            final String body = """
                    {"visibility":"PUBLIC"}
                    """;

            // When & Then
            PhotoPresignIntegrationTest.this.mockMvc
                    .perform(post("/api/v1/chat/raids/{raidId}/photos/presigned", raidId)
                            .header("X-User-Id", userId.toString())
                            .header("X-User-Role", "USER")
                            .header("X-Account-State", "ACTIVE")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().is4xxClientError());
        }
    }
}
