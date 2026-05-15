package kr.echoturtle.e2e.client;

import kr.echoturtle.e2e.fixture.FixtureLoader;
import kr.echoturtle.e2e.fixture.FixtureLoader.Actor;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.net.URI;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Gateway(http://localhost:8080) 경유 E2E HTTP wrapper.
 *
 * <p>Spring {@link RestClient} 기반으로 Gateway 를 경유하는 HTTP 요청을 추상화한다.
 * 쿠키 저장소 역할도 겸하며, {@link #loginFixture(String)} 호출 후
 * actor 별 {@code AUTH_SESSION} 쿠키를 내부에 보관하여 이후 요청에 주입한다.</p>
 *
 * <p><b>설계 결정</b>:
 * <ul>
 *   <li>메서드 본체는 후속 Issue 의 시나리오(Mr227PhotoDeleteFlowTest /
 *       Mr227ScheduledAutoCancelTest) 가 합쳐지면서 구체화된다.
 *       본 Issue 에서는 메서드 시그니처 + RestClient base + cookie store + JSON parse 만 작성한다.</li>
 *   <li>HTTP 오류 응답을 exception 으로 전파하지 않고 {@link ResponseEntity} 로 반환하여
 *       시나리오 테스트가 status code 를 직접 검증할 수 있게 한다.</li>
 *   <li>auth-service 의 {@code /internal/test-fixture/auth/login} 는 Gateway 경유가 아닌
 *       직접 호출이므로 {@link FixtureLoader} 에 위임한다.</li>
 * </ul>
 * </p>
 *
 * @since 2026-05-15
 */
public class E2EClient {

    private static final String AUTH_SESSION_COOKIE = "AUTH_SESSION";

    private final RestClient gatewayClient;
    private final FixtureLoader fixtureLoader;

    /** 현재 로그인된 actor 의 쿠키 값. null 이면 anonymous. */
    @Nullable
    private String currentCookieValue;

    /**
     * Gateway base URL 과 auth-service base URL 로 E2EClient 를 생성한다.
     *
     * @param gatewayBaseUrl     Gateway base URL (예: {@code http://localhost:8080})
     * @param authServiceBaseUrl auth-service base URL (예: {@code http://localhost:8081})
     * @since 2026-05-15
     */
    public E2EClient(final String gatewayBaseUrl, final String authServiceBaseUrl) {
        Objects.requireNonNull(gatewayBaseUrl, "gatewayBaseUrl must not be null");
        Objects.requireNonNull(authServiceBaseUrl, "authServiceBaseUrl must not be null");
        this.gatewayClient = RestClient.builder()
                .baseUrl(gatewayBaseUrl)
                .defaultStatusHandler(status -> true, (request, response) -> {
                    // 에러 응답도 ResponseEntity 로 반환하도록 statusHandler 를 무력화
                })
                .build();
        this.fixtureLoader = new FixtureLoader(authServiceBaseUrl);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // 인증 fixture
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * actorKey 에 해당하는 actor 의 JWT 세션을 발급하고 내부 쿠키 저장소에 보관한다.
     *
     * <p>이후 모든 HTTP 요청은 이 actor 의 {@code AUTH_SESSION} 쿠키를 자동으로 포함한다.
     * actor 를 전환하려면 다시 {@code loginFixture} 를 호출한다.</p>
     *
     * @param actorKey actor 식별 키 ({@link FixtureLoader#ACTOR_ADMIN} 등 상수 사용 권장)
     * @return 발급된 {@link Actor}
     * @since 2026-05-15
     */
    public Actor loginFixture(final String actorKey) {
        final Actor actor = this.fixtureLoader.loginFixture(actorKey);
        this.currentCookieValue = actor.authCookieValue();
        return actor;
    }

    /**
     * 현재 저장된 쿠키를 초기화하여 anonymous(비인증) 상태로 전환한다.
     *
     * @since 2026-05-15
     */
    public void logout() {
        this.currentCookieValue = null;
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Raid CRUD
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * 공식 레이드를 생성한다 — {@code POST /api/v1/raids/official}.
     *
     * <p>메서드 본체는 후속 Issue 에서 구체화된다.
     * 현재는 시그니처 + 전달 파라미터 기록 전용이다.</p>
     *
     * @param title       레이드 제목
     * @param scheduledAt ISO-8601 시작 일시 문자열
     * @param endAt       ISO-8601 종료 일시 문자열
     * @return HTTP 응답 entity (body = raw Map)
     * @since 2026-05-15
     */
    public ResponseEntity<Map> createOfficialRaid(
            final String title,
            final String scheduledAt,
            final String endAt) {
        Objects.requireNonNull(title, "title must not be null");
        Objects.requireNonNull(scheduledAt, "scheduledAt must not be null");
        Objects.requireNonNull(endAt, "endAt must not be null");

        final Map<String, Object> body = Map.of(
                "title", title,
                "scheduledAt", scheduledAt,
                "endAt", endAt
        );

        return this.gatewayClient.post()
                .uri("/api/v1/raids/official")
                .header(HttpHeaders.CONTENT_TYPE, "application/json")
                .header(HttpHeaders.COOKIE, buildCookieHeader())
                .body(body)
                .retrieve()
                .toEntity(Map.class);
    }

    /**
     * 레이드 단건 상태를 조회한다 — {@code GET /api/v1/raids/{raidId}}.
     *
     * @param raidId 레이드 UUID
     * @return HTTP 응답 entity (body = raw Map)
     * @since 2026-05-15
     */
    public ResponseEntity<Map> getRaidStatus(final UUID raidId) {
        Objects.requireNonNull(raidId, "raidId must not be null");

        return this.gatewayClient.get()
                .uri("/api/v1/raids/{raidId}", raidId)
                .header(HttpHeaders.COOKIE, buildCookieHeader())
                .retrieve()
                .toEntity(Map.class);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Participation
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * 레이드 참여를 신청한다 — {@code POST /api/v1/raids/{raidId}/participations}.
     *
     * <p>메서드 본체는 후속 Issue 에서 구체화된다.</p>
     *
     * @param raidId 레이드 UUID
     * @return HTTP 응답 entity
     * @since 2026-05-15
     */
    public ResponseEntity<Map> applyParticipation(final UUID raidId) {
        Objects.requireNonNull(raidId, "raidId must not be null");

        return this.gatewayClient.post()
                .uri("/api/v1/raids/{raidId}/participations", raidId)
                .header(HttpHeaders.COOKIE, buildCookieHeader())
                .retrieve()
                .toEntity(Map.class);
    }

    /**
     * 레이드 참여 인증을 수행한다 — {@code POST /api/v1/raids/{raidId}/participations/verify}.
     *
     * <p>메서드 본체는 후속 Issue 에서 구체화된다.</p>
     *
     * @param raidId       레이드 UUID
     * @param qrTokenHash  현재 활성 QR 토큰 해시
     * @return HTTP 응답 entity
     * @since 2026-05-15
     */
    public ResponseEntity<Map> verifyParticipation(final UUID raidId, final String qrTokenHash) {
        Objects.requireNonNull(raidId, "raidId must not be null");
        Objects.requireNonNull(qrTokenHash, "qrTokenHash must not be null");

        final Map<String, String> body = Map.of("qrTokenHash", qrTokenHash);

        return this.gatewayClient.post()
                .uri("/api/v1/raids/{raidId}/participations/verify", raidId)
                .header(HttpHeaders.CONTENT_TYPE, "application/json")
                .header(HttpHeaders.COOKIE, buildCookieHeader())
                .body(body)
                .retrieve()
                .toEntity(Map.class);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Photo (chat-media)
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * 사진 presigned URL 을 발급한다 — {@code POST /api/v1/chat/raids/{raidId}/photos/presigned}.
     *
     * <p>메서드 본체는 후속 Issue 에서 구체화된다.</p>
     *
     * @param raidId      레이드 UUID
     * @param contentType 업로드 파일 MIME type (예: {@code image/jpeg})
     * @param visibility  공개 범위 (예: {@code PUBLIC})
     * @return HTTP 응답 entity — body 에 {@code photoId}, {@code objectKey}, {@code presignedUrl} 포함
     * @since 2026-05-15
     */
    public ResponseEntity<Map> presignPhoto(
            final UUID raidId,
            final String contentType,
            final String visibility) {
        Objects.requireNonNull(raidId, "raidId must not be null");
        Objects.requireNonNull(contentType, "contentType must not be null");
        Objects.requireNonNull(visibility, "visibility must not be null");

        final Map<String, String> body = Map.of(
                "contentType", contentType,
                "visibility", visibility
        );

        return this.gatewayClient.post()
                .uri("/api/v1/chat/raids/{raidId}/photos/presigned", raidId)
                .header(HttpHeaders.CONTENT_TYPE, "application/json")
                .header(HttpHeaders.COOKIE, buildCookieHeader())
                .body(body)
                .retrieve()
                .toEntity(Map.class);
    }

    /**
     * presigned URL 로 binary 를 직접 PUT 한다.
     *
     * <p>MinIO presigned URL 은 Gateway 를 경유하지 않으므로 새 RestClient 인스턴스를 생성하여 호출한다.
     * 메서드 본체는 후속 Issue 에서 구체화된다.</p>
     *
     * @param presignUrl presigned PUT URL (MinIO 직접 호출 URL)
     * @param binary     업로드할 파일 binary
     * @param contentType MIME type
     * @return HTTP 응답 entity
     * @since 2026-05-15
     */
    public ResponseEntity<Void> uploadObject(
            final String presignUrl,
            final byte[] binary,
            final String contentType) {
        Objects.requireNonNull(presignUrl, "presignUrl must not be null");
        Objects.requireNonNull(binary, "binary must not be null");
        Objects.requireNonNull(contentType, "contentType must not be null");

        // presignUrl 은 MinIO 직접 endpoint 이므로 baseUrl 없이 full URL 로 요청
        return RestClient.create().put()
                .uri(URI.create(presignUrl))
                .header(HttpHeaders.CONTENT_TYPE, contentType)
                .body(binary)
                .retrieve()
                .toBodilessEntity();
    }

    /**
     * 사진 업로드를 확정한다 — {@code POST /api/v1/chat/raids/{raidId}/photos/{photoId}/confirm}.
     *
     * <p>메서드 본체는 후속 Issue 에서 구체화된다.</p>
     *
     * @param raidId    레이드 UUID
     * @param photoId   사진 UUID (presign 응답의 photoId)
     * @param objectKey S3/MinIO object key (presign 응답의 objectKey)
     * @param trashType 쓰레기 종류 (예: {@code PLASTIC_BOTTLE})
     * @return HTTP 응답 entity
     * @since 2026-05-15
     */
    public ResponseEntity<Map> confirmPhoto(
            final UUID raidId,
            final String photoId,
            final String objectKey,
            final String trashType) {
        Objects.requireNonNull(raidId, "raidId must not be null");
        Objects.requireNonNull(photoId, "photoId must not be null");
        Objects.requireNonNull(objectKey, "objectKey must not be null");
        Objects.requireNonNull(trashType, "trashType must not be null");

        final Map<String, String> body = Map.of(
                "objectKey", objectKey,
                "trashType", trashType
        );

        return this.gatewayClient.post()
                .uri("/api/v1/chat/raids/{raidId}/photos/{photoId}/confirm", raidId, photoId)
                .header(HttpHeaders.CONTENT_TYPE, "application/json")
                .header(HttpHeaders.COOKIE, buildCookieHeader())
                .body(body)
                .retrieve()
                .toEntity(Map.class);
    }

    /**
     * 사진 목록을 조회한다 — {@code GET /api/v1/chat/raids/{raidId}/photos}.
     *
     * <p>메서드 본체는 후속 Issue 에서 구체화된다.</p>
     *
     * @param raidId 레이드 UUID
     * @param cursor 커서 값 (null 이면 첫 페이지)
     * @param size   페이지 크기
     * @return HTTP 응답 entity
     * @since 2026-05-15
     */
    public ResponseEntity<Map> listPhotos(
            final UUID raidId,
            @Nullable final String cursor,
            final int size) {
        Objects.requireNonNull(raidId, "raidId must not be null");

        return this.gatewayClient.get()
                .uri(uriBuilder -> {
                    final var builder = uriBuilder
                            .path("/api/v1/chat/raids/{raidId}/photos")
                            .queryParam("size", size);
                    if (cursor != null) {
                        builder.queryParam("cursor", cursor);
                    }
                    return builder.build(raidId);
                })
                .header(HttpHeaders.COOKIE, buildCookieHeader())
                .retrieve()
                .toEntity(Map.class);
    }

    /**
     * 사진을 삭제한다 — {@code DELETE /api/v1/chat/raids/{raidId}/photos/{photoId}}.
     *
     * <p>메서드 본체는 후속 Issue(Mr227PhotoDeleteFlowTest) 에서 구체화된다.</p>
     *
     * @param raidId  레이드 UUID
     * @param photoId 사진 UUID
     * @return HTTP 응답 entity
     * @since 2026-05-15
     */
    public ResponseEntity<Void> deletePhoto(final UUID raidId, final String photoId) {
        Objects.requireNonNull(raidId, "raidId must not be null");
        Objects.requireNonNull(photoId, "photoId must not be null");

        return this.gatewayClient.delete()
                .uri("/api/v1/chat/raids/{raidId}/photos/{photoId}", raidId, photoId)
                .header(HttpHeaders.COOKIE, buildCookieHeader())
                .retrieve()
                .toBodilessEntity();
    }

    /**
     * 사진 binary 스트림을 요청한다 — {@code GET /api/v1/chat/raids/{raidId}/photos/{photoId}/binary}.
     *
     * <p>chat-media-service {@code ChatPhotoController#binary} endpoint 와 1:1 대응한다.
     * 현재 endpoint 는 Phase 1 placeholder 로 501 Not Implemented 를 반환한다.
     * 시나리오에서 {@link org.springframework.http.ResponseEntity#getStatusCode()} 로
     * status code 를 직접 검증할 수 있다.</p>
     *
     * @param raidId  레이드 UUID
     * @param photoId 사진 UUID
     * @return HTTP 응답 entity (현재 501 Not Implemented)
     * @since 2026-05-15
     */
    public ResponseEntity<Map> binary(final UUID raidId, final String photoId) {
        Objects.requireNonNull(raidId, "raidId must not be null");
        Objects.requireNonNull(photoId, "photoId must not be null");

        return this.gatewayClient.get()
                .uri("/api/v1/chat/raids/{raidId}/photos/{photoId}/binary", raidId, photoId)
                .header(HttpHeaders.COOKIE, buildCookieHeader())
                .retrieve()
                .toEntity(Map.class);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Official Record (engagement)
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * 공식 레이드 기록 상세를 조회한다 — {@code GET /api/v1/raid-records/official/{raidId}}.
     *
     * <p>메서드 본체는 후속 Issue 에서 구체화된다.</p>
     *
     * @param raidId 레이드 UUID
     * @return HTTP 응답 entity
     * @since 2026-05-15
     */
    public ResponseEntity<Map> getOfficialRecordDetail(final UUID raidId) {
        Objects.requireNonNull(raidId, "raidId must not be null");

        return this.gatewayClient.get()
                .uri("/api/v1/raid-records/official/{raidId}", raidId)
                .header(HttpHeaders.COOKIE, buildCookieHeader())
                .retrieve()
                .toEntity(Map.class);
    }

    /**
     * 공식 레이드 쓰레기 사진 목록을 조회한다 —
     * {@code GET /api/v1/raid-records/official/{raidId}/trash-photos}.
     *
     * <p>메서드 본체는 후속 Issue 에서 구체화된다.</p>
     *
     * @param raidId    레이드 UUID
     * @param trashType 쓰레기 종류 필터
     * @param cursor    커서 값 (null 이면 첫 페이지)
     * @param size      페이지 크기
     * @return HTTP 응답 entity
     * @since 2026-05-15
     */
    public ResponseEntity<Map> getTrashPhotos(
            final UUID raidId,
            final String trashType,
            @Nullable final String cursor,
            final int size) {
        Objects.requireNonNull(raidId, "raidId must not be null");
        Objects.requireNonNull(trashType, "trashType must not be null");

        return this.gatewayClient.get()
                .uri(uriBuilder -> {
                    final var builder = uriBuilder
                            .path("/api/v1/raid-records/official/{raidId}/trash-photos")
                            .queryParam("trashType", trashType)
                            .queryParam("size", size);
                    if (cursor != null) {
                        builder.queryParam("cursor", cursor);
                    }
                    return builder.build(raidId);
                })
                .header(HttpHeaders.COOKIE, buildCookieHeader())
                .retrieve()
                .toEntity(Map.class);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Raid 강제 완료 (scheduler fixture)
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * 레이드를 강제 완료 상태로 전이한다 — Gateway 경유 또는 직접 호출.
     *
     * <p>후속 Issue(Mr227ScheduledAutoCancelTest) 에서 사용 예정이며,
     * 현재는 시그니처 전용이다.
     * 실제 endpoint 는 {@link kr.echoturtle.e2e.trigger.SchedulerTrigger} 의
     * 설명을 참고한다.</p>
     *
     * @param raidId 강제 완료할 레이드 UUID
     * @return HTTP 응답 entity
     * @since 2026-05-15
     */
    public ResponseEntity<Map> forceCompleteRaid(final UUID raidId) {
        Objects.requireNonNull(raidId, "raidId must not be null");

        return this.gatewayClient.post()
                .uri("/api/v1/raids/{raidId}/complete", raidId)
                .header(HttpHeaders.COOKIE, buildCookieHeader())
                .retrieve()
                .toEntity(Map.class);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // 내부 유틸
    // ─────────────────────────────────────────────────────────────────────────

    private String buildCookieHeader() {
        if (this.currentCookieValue == null) {
            return "";
        }
        return AUTH_SESSION_COOKIE + "=" + this.currentCookieValue;
    }
}
