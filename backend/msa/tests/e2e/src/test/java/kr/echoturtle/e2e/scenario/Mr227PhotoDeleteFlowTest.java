package kr.echoturtle.e2e.scenario;

import kr.echoturtle.e2e.client.E2EClient;
import kr.echoturtle.e2e.config.E2EConfig;
import kr.echoturtle.e2e.fixture.FixtureLoader;
import kr.echoturtle.e2e.fixture.RaidTestFixture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * MR !227 photo lifecycle 종단 검증 시나리오 — presign → confirm → list → delete → list after delete.
 *
 * <p><b>검증 범위</b>: chat-media-service 의 photo lifecycle 만 검증한다.
 * engagement-service 의 record projection ({@code collectionByType[].photoCount},
 * {@code /trash-photos} list) 은 Phase 1 에서 placeholder
 * ({@code NoopRecordTrashPhotoQueryPort}) 이므로 검증 불가 — 해당 검증은
 * {@code RecordTrashPhotoQueryPort} 실 adapter 구현이 머지된 후 본 시나리오 확장
 * 또는 별도 시나리오 신설로 처리한다.</p>
 *
 * <p><b>사전 조건</b>: 9개 서비스가 {@code local} profile 로 기동되고
 * MinIO(기본 포트 9100) 가 기동된 상태에서 {@code -Pe2e=true} 로 실행해야 한다.
 * 이 테스트는 {@code @Tag("e2e")} 로 표시되어 기본 빌드에서는 제외된다.</p>
 *
 * <p><b>시나리오 전략</b>:
 * <ul>
 *   <li>레이드 생성 및 참여 인증은 engagement-service 권한 구조 제약으로 인해
 *       {@link RaidTestFixture} 를 통해 DB 에 직접 seed 한다
 *       (admin actor 의 role 은 HOST 이며 공식 레이드 API 는 ADMIN/SUPER_ADMIN 만 허용).</li>
 *   <li>COMPLETED 전이도 DB 직접 UPDATE 로 처리한다.</li>
 *   <li>사진 업로드/삭제/조회 흐름은 실제 API 를 Gateway 경유로 호출하여 검증한다.</li>
 * </ul>
 * </p>
 *
 * <p><b>outbox worker / S3 실물 삭제 검증</b>:
 * outbox worker 가 S3 object 를 실제로 삭제하고 photo 상태를 DELETED 로 전환하는 검증은
 * chat-media-service outbox relay + MinIO 연동 테스트가 필요하며,
 * 해당 검증은 후속 Issue 에서 별도 시나리오로 신설한다.</p>
 *
 * @since 2026-05-15
 */
@Tag("e2e")
@DisplayName("MR !227 — chat-media photo lifecycle: presign → confirm → list → delete → list after delete (engagement projection 제외)")
class Mr227PhotoDeleteFlowTest {

    // ─────────────────────────────────────────────────────────────────────────
    // 1x1 pixel JPEG binary (최소 유효 JPEG — MinIO PUT 검증 용도)
    // ─────────────────────────────────────────────────────────────────────────
    private static final byte[] FIXTURE_JPEG = {
            (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00, 0x10,
            (byte) 0x4A, 0x46, 0x49, 0x46, 0x00, 0x01, 0x01, 0x00, 0x00, 0x01,
            0x00, 0x01, 0x00, 0x00, (byte) 0xFF, (byte) 0xDB, 0x00, 0x43, 0x00,
            0x08, 0x06, 0x06, 0x07, 0x06, 0x05, 0x08, 0x07, 0x07, 0x07, 0x09,
            0x09, 0x08, 0x0A, 0x0C, 0x14, 0x0D, 0x0C, 0x0B, 0x0B, 0x0C, 0x19,
            0x12, 0x13, 0x0F, 0x14, 0x1D, 0x1A, 0x1F, 0x1E, 0x1D, 0x1A, 0x1C,
            0x1C, 0x20, 0x24, 0x2E, 0x27, 0x20, 0x22, 0x2C, 0x23, 0x1C, 0x1C,
            0x28, 0x37, 0x29, 0x2C, 0x30, 0x31, 0x34, 0x34, 0x34, 0x1F, 0x27,
            0x39, 0x3D, 0x38, 0x32, 0x3C, 0x2E, 0x33, 0x34, 0x32, (byte) 0xFF,
            (byte) 0xC0, 0x00, 0x0B, 0x08, 0x00, 0x01, 0x00, 0x01, 0x01, 0x01,
            0x11, 0x00, (byte) 0xFF, (byte) 0xC4, 0x00, 0x1F, 0x00, 0x00, 0x01,
            0x05, 0x01, 0x01, 0x01, 0x01, 0x01, 0x01, 0x00, 0x00, 0x00, 0x00,
            0x00, 0x00, 0x00, 0x00, 0x01, 0x02, 0x03, 0x04, 0x05, 0x06, 0x07,
            0x08, 0x09, 0x0A, 0x0B, (byte) 0xFF, (byte) 0xC4, 0x00, (byte) 0xB5,
            0x10, 0x00, 0x02, 0x01, 0x03, 0x03, 0x02, 0x04, 0x03, 0x05, 0x05,
            0x04, 0x04, 0x00, 0x00, 0x01, 0x7D, 0x01, 0x02, 0x03, 0x00, 0x04,
            0x11, 0x05, 0x12, 0x21, 0x31, 0x41, 0x06, 0x13, 0x51, 0x61, 0x07,
            0x22, 0x71, 0x14, 0x32, (byte) 0x81, (byte) 0x91, (byte) 0xA1, 0x08,
            0x23, 0x42, (byte) 0xB1, (byte) 0xC1, 0x15, 0x52, (byte) 0xD1,
            (byte) 0xF0, 0x24, 0x33, 0x62, 0x72, (byte) 0x82, 0x09, 0x0A, 0x16,
            0x17, 0x18, 0x19, 0x1A, 0x25, 0x26, 0x27, 0x28, 0x29, 0x2A, 0x34,
            0x35, 0x36, 0x37, 0x38, 0x39, 0x3A, 0x43, 0x44, 0x45, 0x46, 0x47,
            0x48, 0x49, 0x4A, 0x53, 0x54, 0x55, 0x56, 0x57, 0x58, 0x59, 0x5A,
            0x63, 0x64, 0x65, 0x66, 0x67, 0x68, 0x69, 0x6A, 0x73, 0x74, 0x75,
            0x76, 0x77, 0x78, 0x79, 0x7A, (byte) 0x83, (byte) 0x84, (byte) 0x85,
            (byte) 0x86, (byte) 0x87, (byte) 0x88, (byte) 0x89, (byte) 0x8A,
            (byte) 0x92, (byte) 0x93, (byte) 0x94, (byte) 0x95, (byte) 0x96,
            (byte) 0x97, (byte) 0x98, (byte) 0x99, (byte) 0x9A, (byte) 0xA2,
            (byte) 0xA3, (byte) 0xA4, (byte) 0xA5, (byte) 0xA6, (byte) 0xA7,
            (byte) 0xA8, (byte) 0xA9, (byte) 0xAA, (byte) 0xB2, (byte) 0xB3,
            (byte) 0xB4, (byte) 0xB5, (byte) 0xB6, (byte) 0xB7, (byte) 0xB8,
            (byte) 0xB9, (byte) 0xBA, (byte) 0xC2, (byte) 0xC3, (byte) 0xC4,
            (byte) 0xC5, (byte) 0xC6, (byte) 0xC7, (byte) 0xC8, (byte) 0xC9,
            (byte) 0xCA, (byte) 0xD2, (byte) 0xD3, (byte) 0xD4, (byte) 0xD5,
            (byte) 0xD6, (byte) 0xD7, (byte) 0xD8, (byte) 0xD9, (byte) 0xDA,
            (byte) 0xE1, (byte) 0xE2, (byte) 0xE3, (byte) 0xE4, (byte) 0xE5,
            (byte) 0xE6, (byte) 0xE7, (byte) 0xE8, (byte) 0xE9, (byte) 0xEA,
            (byte) 0xF1, (byte) 0xF2, (byte) 0xF3, (byte) 0xF4, (byte) 0xF5,
            (byte) 0xF6, (byte) 0xF7, (byte) 0xF8, (byte) 0xF9, (byte) 0xFA,
            (byte) 0xFF, (byte) 0xDA, 0x00, 0x08, 0x01, 0x01, 0x00, 0x00, 0x3F,
            0x00, (byte) 0xFB, (byte) 0xF5, (byte) 0xFF, (byte) 0xD9
    };

    private E2EClient client;
    private RaidTestFixture raidFixture;
    private UUID seededRaidId;
    private UUID participantUserId;

    /**
     * 각 테스트 전에 E2EClient 와 RaidTestFixture 를 초기화하고
     * ACTIVE 레이드 + VERIFIED 참여를 DB 에 직접 seed 한다.
     *
     * @since 2026-05-15
     */
    @BeforeEach
    void setUp() {
        this.client = new E2EClient(E2EConfig.gatewayBaseUrl(), E2EConfig.authServiceBaseUrl());

        final var dataSource = new DriverManagerDataSource(
                E2EConfig.engagementDbUrl(),
                E2EConfig.engagementDbUsername(),
                E2EConfig.engagementDbPassword()
        );
        dataSource.setDriverClassName("org.postgresql.Driver");
        this.raidFixture = new RaidTestFixture(new JdbcTemplate(dataSource));

        final OffsetDateTime now = OffsetDateTime.now();
        final UUID adminUserId = UUID.fromString("00000000-0000-0000-0000-000000000001");
        this.participantUserId = UUID.fromString("00000000-0000-0000-0000-000000000002");

        // Step 1: ACTIVE 공식 레이드 직접 seed (API 권한 제약 우회)
        this.seededRaidId = this.raidFixture.seedActiveRaid(
                adminUserId,
                now.minusMinutes(10),
                now.plusHours(2)
        );

        // Step 2: VERIFIED 참여 직접 seed (QR 토큰 인증 플로우 우회)
        this.raidFixture.seedVerifiedParticipation(this.seededRaidId, this.participantUserId);

        // participant actor 로 로그인
        this.client.loginFixture(FixtureLoader.ACTOR_PARTICIPANT);
    }

    /**
     * 각 테스트 후 seed 된 레이드 참여 및 레이드를 정리한다.
     *
     * @since 2026-05-15
     */
    @AfterEach
    void tearDown() {
        if (this.seededRaidId != null) {
            this.raidFixture.deleteParticipationsByRaid(this.seededRaidId);
            this.raidFixture.deleteRaid(this.seededRaidId);
        }
    }

    /**
     * chat-media photo lifecycle golden flow 를 검증한다 — Step 3~9.
     *
     * <p>Step 1 (레이드 생성), Step 2 (참여 인증) 는 {@link BeforeEach} 에서 DB fixture 로 처리한다.</p>
     *
     * <p>engagement-service record projection (Step 5/6: {@code collectionByType[].photoCount},
     * {@code /trash-photos} 포함 여부) 과 projection lag 검증 (Step 10/11) 은
     * {@code NoopRecordTrashPhotoQueryPort} 가 빈 목록을 반환하는 Phase 1 placeholder 이므로
     * 본 시나리오에서 제외한다. 해당 검증은 실 adapter 구현 머지 후 별도 처리한다.</p>
     *
     * @since 2026-05-15
     */
    @Test
    @DisplayName("chat-media photo lifecycle golden flow — presign → PUT → confirm → list → delete → list after delete")
    void mr227_photo_lifecycle_chat_media_only() {
        // ── Step 3: photo presign ─────────────────────────────────────────────
        final ResponseEntity<Map> presignResp = this.client.presignPhoto(
                this.seededRaidId,
                "image/jpeg",
                "PUBLIC"
        );
        assertThat(presignResp.getStatusCode().value())
                .as("presign 응답은 201 이어야 한다")
                .isEqualTo(HttpStatus.CREATED.value());

        final Map<?, ?> presignBody = presignResp.getBody();
        assertThat(presignBody).isNotNull();
        final String photoId = (String) presignBody.get("photoId");
        final String presignedUrl = (String) presignBody.get("presignedUrl");
        final String objectKey = (String) presignBody.get("objectKey");
        assertThat(photoId).as("photoId 는 비어있으면 안 된다").isNotBlank();
        assertThat(presignedUrl).as("presignedUrl 은 비어있으면 안 된다").isNotBlank();
        assertThat(objectKey).as("objectKey 는 비어있으면 안 된다").isNotBlank();

        // ── Step 3: MinIO PUT ─────────────────────────────────────────────────
        final ResponseEntity<Void> uploadResp = this.client.uploadObject(
                presignedUrl,
                FIXTURE_JPEG,
                "image/jpeg"
        );
        assertThat(uploadResp.getStatusCode().value())
                .as("MinIO PUT 응답은 200 이어야 한다")
                .isEqualTo(HttpStatus.OK.value());

        // ── Step 3: confirm (trashType=PLASTIC_BOTTLE) ─────────────────────────
        final ResponseEntity<Map> confirmResp = this.client.confirmPhoto(
                this.seededRaidId,
                photoId,
                objectKey,
                "PLASTIC_BOTTLE"
        );
        assertThat(confirmResp.getStatusCode().value())
                .as("confirm 응답은 200 이어야 한다")
                .isEqualTo(HttpStatus.OK.value());

        final Map<?, ?> confirmBody = confirmResp.getBody();
        assertThat(confirmBody).isNotNull();
        assertThat(confirmBody.get("uploaderNickname"))
                .as("uploaderNickname 은 비어있으면 안 된다")
                .isNotNull();
        assertThat(confirmBody.get("canDelete"))
                .as("업로드한 본인이므로 canDelete=true 이어야 한다")
                .isEqualTo(true);

        // ── Step 3.5: confirm 후 photo 목록에 해당 photo 가 포함되어야 한다 ──
        // listPhotos 가 빈 배열을 항상 반환하는 회귀를 잡기 위한 positive 검증 — 삭제 후 미포함만 검증하면 false negative 가 생긴다.
        final ResponseEntity<Map> listAfterConfirmResp = this.client.listPhotos(
                this.seededRaidId,
                null,
                20
        );
        assertThat(listAfterConfirmResp.getStatusCode().value())
                .as("confirm 후 photo 목록 응답은 200 이어야 한다")
                .isEqualTo(HttpStatus.OK.value());

        final Map<?, ?> listAfterConfirmBody = listAfterConfirmResp.getBody();
        assertThat(listAfterConfirmBody).isNotNull();
        @SuppressWarnings("unchecked")
        final List<Map<?, ?>> photosAfterConfirm = (List<Map<?, ?>>) listAfterConfirmBody.get("photos");
        assertThat(photosAfterConfirm)
                .as("confirm 후 photo 목록에 해당 photo 가 photoId/trashType/canDelete=true 로 포함되어야 한다")
                .anySatisfy(p -> {
                    assertThat(p.get("photoId")).isEqualTo(photoId);
                    assertThat(p.get("trashType")).isEqualTo("PLASTIC_BOTTLE");
                    assertThat(p.get("canDelete")).isEqualTo(true);
                });

        // ── Step 4: 레이드 COMPLETED 전이 (DB 직접 UPDATE) ──────────────────
        this.raidFixture.updateRaidToCompleted(this.seededRaidId);

        // ── Step 7: DELETE /photos/{photoId} → 204 ───────────────────────────
        final ResponseEntity<Void> deleteResp = this.client.deletePhoto(this.seededRaidId, photoId);
        assertThat(deleteResp.getStatusCode().value())
                .as("photo 삭제 응답은 204 이어야 한다")
                .isEqualTo(HttpStatus.NO_CONTENT.value());

        // ── Step 8: GET /photos 목록 → photo 미포함 (deleteStatus=DELETE_REQUESTED) ──
        final ResponseEntity<Map> listAfterDeleteResp = this.client.listPhotos(
                this.seededRaidId,
                null,
                20
        );
        assertThat(listAfterDeleteResp.getStatusCode().value())
                .as("photo 목록 조회는 200 이어야 한다")
                .isEqualTo(HttpStatus.OK.value());

        final Map<?, ?> listBody = listAfterDeleteResp.getBody();
        assertThat(listBody).isNotNull();
        @SuppressWarnings("unchecked")
        final List<Map<?, ?>> photosAfterDelete = (List<Map<?, ?>>) listBody.get("photos");
        assertThat(photosAfterDelete)
                .as("삭제 요청 후 photo 목록에서 해당 photo 가 제외되어야 한다")
                .noneSatisfy(p -> assertThat(p.get("photoId")).isEqualTo(photoId));

        // ── Step 9: GET /photos/{photoId}/binary → 404 또는 410 또는 501 ─────
        // Phase 1 에서는 binary endpoint 가 501 Not Implemented 반환.
        // 삭제 처리 이후 404/410 을 반환하도록 구현되면 해당 status 도 허용한다.
        final ResponseEntity<Map> binaryResp = this.client.binary(this.seededRaidId, photoId);
        assertThat(binaryResp.getStatusCode().value())
                .as("binary 조회는 404, 410, 501 중 하나이어야 한다 (Phase 1 placeholder 포함)")
                .isIn(404, 410, 501);
    }
}
