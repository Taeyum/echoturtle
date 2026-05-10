package kr.echoturtle.monolithicapp.chatmedia.photo.api;

import kr.echoturtle.monolithicapp.auth.infrastructure.security.FetchMetadataCsrfFilter;
import kr.echoturtle.monolithicapp.common.security.ExpireRefreshCookieProvider;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.GuestSessionFilter;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.JwtAuthFilter;
import kr.echoturtle.monolithicapp.chatmedia.error.ChatErrorCode;
import kr.echoturtle.monolithicapp.chatmedia.photo.api.dto.PhotoCursorResponse;
import kr.echoturtle.monolithicapp.chatmedia.photo.api.dto.PhotoResponse;
import kr.echoturtle.monolithicapp.chatmedia.photo.api.dto.PresignResponse;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.chatmedia.photo.application.PhotoConfirmService;
import kr.echoturtle.monolithicapp.chatmedia.photo.application.PhotoDeleteService;
import kr.echoturtle.monolithicapp.chatmedia.photo.application.PhotoPresignService;
import kr.echoturtle.monolithicapp.chatmedia.photo.application.PhotoQueryService;
import kr.echoturtle.monolithicapp.chatmedia.photo.domain.PhotoVisibility;
import kr.echoturtle.monolithicapp.common.api.GlobalExceptionHandler;
import kr.echoturtle.monolithicapp.common.api.ProblemDetailFactory;
import kr.echoturtle.monolithicapp.common.config.ClockConfig;
import kr.echoturtle.monolithicapp.common.security.GuestAuthentication;
import kr.echoturtle.monolithicapp.common.security.GuestPrincipal;
import kr.echoturtle.monolithicapp.common.security.UserAuthentication;
import kr.echoturtle.monolithicapp.common.security.UserPrincipal;
import kr.echoturtle.monolithicapp.common.trash.TrashReportType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willDoNothing;
import static org.mockito.BDDMockito.willThrow;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@link ChatPhotoController} presign/confirm 엔드포인트 contract 고정 테스트.
 *
 * <p>presign 응답의 photoId/uploadUrl/expiresIn/objectKey 와
 * confirm 응답의 photoId/imageUrl/visibility/uploadedAt 필드를 JsonPath 로 고정한다.
 * internal 필드(objectKey/uploaderId/contentType/raidId)가 confirm 응답에 노출되지 않음을 함께 검증한다.</p>
 *
 * @since 2026-04-26
 */
@WebMvcTest(
        controllers = ChatPhotoController.class,
        excludeFilters = {
                @ComponentScan.Filter(
                        type = FilterType.ASSIGNABLE_TYPE,
                        classes = {GuestSessionFilter.class, JwtAuthFilter.class, FetchMetadataCsrfFilter.class}
                )
        }
)
@Import({GlobalExceptionHandler.class, ProblemDetailFactory.class, ClockConfig.class, ProblemDetailFactory.class, ClockConfig.class})
class ChatPhotoControllerContractTest {

    private static final String RAID_ID   = "11111111-1111-1111-1111-111111111111";
    private static final String PHOTO_ID  = "22222222-2222-2222-2222-222222222222";
    private static final String OBJECT_KEY = "raids/" + RAID_ID + "/photos/" + PHOTO_ID + ".jpg";
    private static final String IMAGE_URL  =
            "http://localhost:8080/api/v1/chat/raids/" + RAID_ID + "/photos/" + PHOTO_ID + "/binary";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PhotoPresignService photoPresignService;

    @MockitoBean
    private PhotoConfirmService photoConfirmService;

    @MockitoBean
    private PhotoQueryService photoQueryService;

    @MockitoBean
    private PhotoDeleteService photoDeleteService;

    @MockitoBean
    private ExpireRefreshCookieProvider expireRefreshCookieProvider;

    // -----------------------------------------------------------------------
    // 공통 픽스처 헬퍼
    // -----------------------------------------------------------------------

    private static UserAuthentication userAuth() {
        final UserPrincipal principal = new UserPrincipal(
                UUID.randomUUID(), "USER", "ACTIVE", null);
        return new UserAuthentication(principal);
    }

    private static GuestAuthentication guestAuth() {
        final GuestPrincipal principal = new GuestPrincipal(UUID.randomUUID(), UUID.randomUUID());
        return new GuestAuthentication(principal);
    }

    private static PresignResponse stubPresignResponse() {
        return new PresignResponse(
                UUID.fromString(PHOTO_ID),
                "https://s3.example.com/presigned-put-url?X-Amz-Signature=abc",
                300L,
                OBJECT_KEY
        );
    }

    private static PhotoResponse stubPhotoResponse() {
        return new PhotoResponse(
                UUID.fromString(PHOTO_ID),
                IMAGE_URL,
                PhotoVisibility.PUBLIC,
                OffsetDateTime.of(2026, 4, 26, 10, 0, 0, 0, ZoneOffset.UTC),
                "테스터",
                null,
                true
        );
    }

    // -----------------------------------------------------------------------
    // presigned 엔드포인트 contract
    // -----------------------------------------------------------------------

    /**
     * presign 응답 4개 필드(photoId/uploadUrl/expiresIn/objectKey)를 고정한다.
     */
    @Nested
    @DisplayName("presign 응답 contract — POST /api/v1/chat/raids/{raidId}/photos/presigned")
    class PresignContract {

        @Test
        @DisplayName("presign 응답에 photoId 필드가 존재한다")
        void presign_response_contains_photoId() throws Exception {
            // Given
            given(photoPresignService.issuePresign(
                    eq(UUID.fromString(RAID_ID)), any(UUID.class), any(), any()))
                    .willReturn(stubPresignResponse());

            // When & Then
            mockMvc.perform(post("/api/v1/chat/raids/{raidId}/photos/presigned", RAID_ID)
                            .with(authentication(userAuth()))
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"contentType\":\"image/jpeg\",\"visibility\":\"PUBLIC\"}"))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.photoId").value(PHOTO_ID));
        }

        @Test
        @DisplayName("presign 응답에 uploadUrl 필드가 존재한다")
        void presign_response_contains_uploadUrl() throws Exception {
            // Given
            given(photoPresignService.issuePresign(
                    eq(UUID.fromString(RAID_ID)), any(UUID.class), any(), any()))
                    .willReturn(stubPresignResponse());

            // When & Then
            mockMvc.perform(post("/api/v1/chat/raids/{raidId}/photos/presigned", RAID_ID)
                            .with(authentication(userAuth()))
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"contentType\":\"image/jpeg\",\"visibility\":\"PUBLIC\"}"))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.uploadUrl").exists());
        }

        @Test
        @DisplayName("presign 응답에 expiresIn 필드가 존재한다")
        void presign_response_contains_expiresIn() throws Exception {
            // Given
            given(photoPresignService.issuePresign(
                    eq(UUID.fromString(RAID_ID)), any(UUID.class), any(), any()))
                    .willReturn(stubPresignResponse());

            // When & Then
            mockMvc.perform(post("/api/v1/chat/raids/{raidId}/photos/presigned", RAID_ID)
                            .with(authentication(userAuth()))
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"contentType\":\"image/jpeg\",\"visibility\":\"PUBLIC\"}"))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.expiresIn").value(300));
        }

        @Test
        @DisplayName("presign 응답에 objectKey 필드가 존재한다")
        void presign_response_contains_objectKey() throws Exception {
            // Given
            given(photoPresignService.issuePresign(
                    eq(UUID.fromString(RAID_ID)), any(UUID.class), any(), any()))
                    .willReturn(stubPresignResponse());

            // When & Then
            mockMvc.perform(post("/api/v1/chat/raids/{raidId}/photos/presigned", RAID_ID)
                            .with(authentication(userAuth()))
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"contentType\":\"image/jpeg\",\"visibility\":\"PUBLIC\"}"))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.objectKey").value(OBJECT_KEY));
        }

        @Test
        @DisplayName("presign 4개 필드를 한 번에 검증한다 — contract 전체 고정")
        void presign_response_fields_are_fixed() throws Exception {
            // Given
            given(photoPresignService.issuePresign(
                    eq(UUID.fromString(RAID_ID)), any(UUID.class), any(), any()))
                    .willReturn(stubPresignResponse());

            // When & Then
            mockMvc.perform(post("/api/v1/chat/raids/{raidId}/photos/presigned", RAID_ID)
                            .with(authentication(userAuth()))
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"contentType\":\"image/jpeg\",\"visibility\":\"PUBLIC\"}"))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.photoId").value(PHOTO_ID))
                    .andExpect(jsonPath("$.uploadUrl").exists())
                    .andExpect(jsonPath("$.expiresIn").isNumber())
                    .andExpect(jsonPath("$.objectKey").value(OBJECT_KEY));
        }

        @Test
        @DisplayName("인증 없이 presign 요청 시 401을 반환한다")
        void presign_without_authentication_returns_401() throws Exception {
            // When & Then
            mockMvc.perform(post("/api/v1/chat/raids/{raidId}/photos/presigned", RAID_ID)
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"contentType\":\"image/jpeg\",\"visibility\":\"PUBLIC\"}"))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("contentType 누락 시 400을 반환한다")
        void presign_without_contentType_returns_400() throws Exception {
            // When & Then
            mockMvc.perform(post("/api/v1/chat/raids/{raidId}/photos/presigned", RAID_ID)
                            .with(authentication(userAuth()))
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"visibility\":\"PUBLIC\"}"))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("지원하지 않는 contentType 으로 요청 시 400을 반환한다")
        void presign_with_unsupported_contentType_returns_400() throws Exception {
            // When & Then
            mockMvc.perform(post("/api/v1/chat/raids/{raidId}/photos/presigned", RAID_ID)
                            .with(authentication(userAuth()))
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"contentType\":\"application/pdf\",\"visibility\":\"PUBLIC\"}"))
                    .andExpect(status().isBadRequest());
        }
    }

    // -----------------------------------------------------------------------
    // confirm 엔드포인트 contract
    // -----------------------------------------------------------------------

    /**
     * confirm 응답 4개 외부 필드(photoId/imageUrl/visibility/uploadedAt)를 고정하고
     * internal 필드(objectKey/uploaderId/contentType/raidId)가 노출되지 않음을 검증한다.
     */
    @Nested
    @DisplayName("confirm 응답 contract — POST /api/v1/chat/raids/{raidId}/photos/{photoId}/confirm")
    class ConfirmContract {

        @Test
        @DisplayName("confirm 응답에 photoId 필드가 존재한다")
        void confirm_response_contains_photoId() throws Exception {
            // Given
            given(photoConfirmService.confirm(
                    eq(UUID.fromString(RAID_ID)), eq(UUID.fromString(PHOTO_ID)), any(UUID.class), eq(OBJECT_KEY), eq(TrashReportType.CIGARETTE)))
                    .willReturn(stubPhotoResponse());

            // When & Then
            mockMvc.perform(post("/api/v1/chat/raids/{raidId}/photos/{photoId}/confirm",
                            RAID_ID, PHOTO_ID)
                            .with(authentication(userAuth()))
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"objectKey\":\"" + OBJECT_KEY + "\",\"trashType\":\"CIGARETTE\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.photoId").value(PHOTO_ID));
        }

        @Test
        @DisplayName("confirm 응답에 imageUrl 필드가 존재한다")
        void confirm_response_contains_imageUrl() throws Exception {
            // Given
            given(photoConfirmService.confirm(
                    eq(UUID.fromString(RAID_ID)), eq(UUID.fromString(PHOTO_ID)), any(UUID.class), eq(OBJECT_KEY), eq(TrashReportType.CIGARETTE)))
                    .willReturn(stubPhotoResponse());

            // When & Then
            mockMvc.perform(post("/api/v1/chat/raids/{raidId}/photos/{photoId}/confirm",
                            RAID_ID, PHOTO_ID)
                            .with(authentication(userAuth()))
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"objectKey\":\"" + OBJECT_KEY + "\",\"trashType\":\"CIGARETTE\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.imageUrl").value(IMAGE_URL));
        }

        @Test
        @DisplayName("confirm 응답에 visibility 필드가 존재한다")
        void confirm_response_contains_visibility() throws Exception {
            // Given
            given(photoConfirmService.confirm(
                    eq(UUID.fromString(RAID_ID)), eq(UUID.fromString(PHOTO_ID)), any(UUID.class), eq(OBJECT_KEY), eq(TrashReportType.CIGARETTE)))
                    .willReturn(stubPhotoResponse());

            // When & Then
            mockMvc.perform(post("/api/v1/chat/raids/{raidId}/photos/{photoId}/confirm",
                            RAID_ID, PHOTO_ID)
                            .with(authentication(userAuth()))
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"objectKey\":\"" + OBJECT_KEY + "\",\"trashType\":\"CIGARETTE\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.visibility").value("PUBLIC"));
        }

        @Test
        @DisplayName("confirm 응답에 uploadedAt 필드가 존재한다")
        void confirm_response_contains_uploadedAt() throws Exception {
            // Given
            given(photoConfirmService.confirm(
                    eq(UUID.fromString(RAID_ID)), eq(UUID.fromString(PHOTO_ID)), any(UUID.class), eq(OBJECT_KEY), eq(TrashReportType.CIGARETTE)))
                    .willReturn(stubPhotoResponse());

            // When & Then
            mockMvc.perform(post("/api/v1/chat/raids/{raidId}/photos/{photoId}/confirm",
                            RAID_ID, PHOTO_ID)
                            .with(authentication(userAuth()))
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"objectKey\":\"" + OBJECT_KEY + "\",\"trashType\":\"CIGARETTE\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.uploadedAt").exists());
        }

        @Test
        @DisplayName("confirm 4개 외부 필드를 한 번에 검증한다 — contract 전체 고정")
        void confirm_response_fields_are_fixed() throws Exception {
            // Given
            given(photoConfirmService.confirm(
                    eq(UUID.fromString(RAID_ID)), eq(UUID.fromString(PHOTO_ID)), any(UUID.class), eq(OBJECT_KEY), eq(TrashReportType.CIGARETTE)))
                    .willReturn(stubPhotoResponse());

            // When & Then
            mockMvc.perform(post("/api/v1/chat/raids/{raidId}/photos/{photoId}/confirm",
                            RAID_ID, PHOTO_ID)
                            .with(authentication(userAuth()))
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"objectKey\":\"" + OBJECT_KEY + "\",\"trashType\":\"CIGARETTE\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.photoId").value(PHOTO_ID))
                    .andExpect(jsonPath("$.imageUrl").value(IMAGE_URL))
                    .andExpect(jsonPath("$.visibility").isString())
                    .andExpect(jsonPath("$.uploadedAt").exists())
                    .andExpect(jsonPath("$.uploaderNickname").value("테스터"))
                    .andExpect(jsonPath("$.uploaderProfileImageUrl").doesNotExist())
                    .andExpect(jsonPath("$.canDelete").value(true));
        }

        @Test
        @DisplayName("confirm 응답에 objectKey internal 필드가 존재하지 않는다")
        void confirm_response_does_not_contain_objectKey() throws Exception {
            // Given
            given(photoConfirmService.confirm(
                    eq(UUID.fromString(RAID_ID)), eq(UUID.fromString(PHOTO_ID)), any(UUID.class), eq(OBJECT_KEY), eq(TrashReportType.CIGARETTE)))
                    .willReturn(stubPhotoResponse());

            // When & Then
            mockMvc.perform(post("/api/v1/chat/raids/{raidId}/photos/{photoId}/confirm",
                            RAID_ID, PHOTO_ID)
                            .with(authentication(userAuth()))
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"objectKey\":\"" + OBJECT_KEY + "\",\"trashType\":\"CIGARETTE\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.objectKey").doesNotExist())
                    .andExpect(jsonPath("$.uploaderId").doesNotExist())
                    .andExpect(jsonPath("$.contentType").doesNotExist())
                    .andExpect(jsonPath("$.raidId").doesNotExist());
        }

        @Test
        @DisplayName("인증 없이 confirm 요청 시 401을 반환한다")
        void confirm_without_authentication_returns_401() throws Exception {
            // When & Then
            mockMvc.perform(post("/api/v1/chat/raids/{raidId}/photos/{photoId}/confirm",
                            RAID_ID, PHOTO_ID)
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"objectKey\":\"" + OBJECT_KEY + "\",\"trashType\":\"CIGARETTE\"}"))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("objectKey 누락 시 400을 반환한다")
        void confirm_without_objectKey_returns_400() throws Exception {
            // When & Then
            mockMvc.perform(post("/api/v1/chat/raids/{raidId}/photos/{photoId}/confirm",
                            RAID_ID, PHOTO_ID)
                            .with(authentication(userAuth()))
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"trashType\":\"CIGARETTE\"}"))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("trashType 누락 시 400을 반환한다")
        void confirm_without_trashType_returns_400() throws Exception {
            // When & Then
            mockMvc.perform(post("/api/v1/chat/raids/{raidId}/photos/{photoId}/confirm",
                            RAID_ID, PHOTO_ID)
                            .with(authentication(userAuth()))
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"objectKey\":\"" + OBJECT_KEY + "\"}"))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("trashType 으로 9종 enum 외 값 입력 시 400을 반환한다")
        void confirm_with_invalid_trashType_returns_400() throws Exception {
            // When & Then
            mockMvc.perform(post("/api/v1/chat/raids/{raidId}/photos/{photoId}/confirm",
                            RAID_ID, PHOTO_ID)
                            .with(authentication(userAuth()))
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"objectKey\":\"" + OBJECT_KEY + "\",\"trashType\":\"UNKNOWN\"}"))
                    .andExpect(status().isBadRequest());
        }
    }

    // -----------------------------------------------------------------------
    // presign 201 / confirm 200 성공 코드 고정 (production draft 승격 조건)
    // -----------------------------------------------------------------------

    /**
     * presign 201 Created / confirm 200 OK success code를 contract로 고정한다.
     */
    @Nested
    @DisplayName("success code envelope — presign 201 / confirm 200 고정")
    class SuccessCode {

        @Test
        @DisplayName("presign 성공은 201 Created를 반환한다")
        void presign_성공은_201_Created() throws Exception {
            // Given
            given(photoPresignService.issuePresign(
                    eq(UUID.fromString(RAID_ID)), any(UUID.class), any(), any()))
                    .willReturn(stubPresignResponse());

            // When & Then
            mockMvc.perform(post("/api/v1/chat/raids/{raidId}/photos/presigned", RAID_ID)
                            .with(authentication(userAuth()))
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"contentType\":\"image/jpeg\",\"visibility\":\"PUBLIC\"}"))
                    .andExpect(status().isCreated());
        }

        @Test
        @DisplayName("confirm 성공은 200 OK를 반환한다")
        void confirm_성공은_200_OK() throws Exception {
            // Given
            given(photoConfirmService.confirm(
                    eq(UUID.fromString(RAID_ID)), eq(UUID.fromString(PHOTO_ID)),
                    any(UUID.class), eq(OBJECT_KEY), eq(TrashReportType.CIGARETTE)))
                    .willReturn(stubPhotoResponse());

            // When & Then
            mockMvc.perform(post("/api/v1/chat/raids/{raidId}/photos/{photoId}/confirm",
                            RAID_ID, PHOTO_ID)
                            .with(authentication(userAuth()))
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"objectKey\":\"" + OBJECT_KEY + "\",\"trashType\":\"CIGARETTE\"}"))
                    .andExpect(status().isOk());
        }
    }

    // -----------------------------------------------------------------------
    // CHAT_011 / CHAT_014 error envelope 고정 (production draft 승격 조건)
    // -----------------------------------------------------------------------

    /**
     * CHAT_011(PHOTO_FILE_TOO_LARGE) / CHAT_014(PHOTO_ID_MISMATCH) error envelope을 contract로 고정한다.
     */
    @Nested
    @DisplayName("error envelope — CHAT_011 / CHAT_014 고정")
    class ErrorEnvelope {

        @Test
        @DisplayName("파일 크기 초과는 400 CHAT_011 PHOTO_FILE_TOO_LARGE envelope을 반환한다")
        void 파일_크기_초과는_400_CHAT_011_PHOTO_FILE_TOO_LARGE() throws Exception {
            // Given
            willThrow(new BusinessException(ChatErrorCode.PHOTO_FILE_TOO_LARGE))
                    .given(photoPresignService).issuePresign(any(), any(), any(), any());

            // When & Then
            mockMvc.perform(post("/api/v1/chat/raids/{raidId}/photos/presigned", RAID_ID)
                            .with(authentication(userAuth()))
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"contentType\":\"image/jpeg\",\"visibility\":\"PUBLIC\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("CHAT_011"))
                    .andExpect(jsonPath("$.status").value(400))
                    .andExpect(jsonPath("$.instance").exists())
                    .andExpect(jsonPath("$.type").isString())
                    .andExpect(jsonPath("$.title").isString())
                    .andExpect(jsonPath("$.detail").isString());
        }

        @Test
        @DisplayName("confirm photoId objectKey mismatch는 400 CHAT_014 PHOTO_ID_MISMATCH envelope을 반환한다")
        void confirm_photoId_objectKey_mismatch는_400_CHAT_014_PHOTO_ID_MISMATCH() throws Exception {
            // Given
            willThrow(new BusinessException(ChatErrorCode.PHOTO_ID_MISMATCH))
                    .given(photoConfirmService).confirm(any(), any(), any(), any(), any());

            // When & Then
            mockMvc.perform(post("/api/v1/chat/raids/{raidId}/photos/{photoId}/confirm",
                            RAID_ID, PHOTO_ID)
                            .with(authentication(userAuth()))
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"objectKey\":\"" + OBJECT_KEY + "\",\"trashType\":\"CIGARETTE\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("CHAT_014"))
                    .andExpect(jsonPath("$.status").value(400))
                    .andExpect(jsonPath("$.instance").exists())
                    .andExpect(jsonPath("$.type").isString())
                    .andExpect(jsonPath("$.title").isString())
                    .andExpect(jsonPath("$.detail").isString());
        }
    }

    // -----------------------------------------------------------------------
    // listPhotos GET 엔드포인트 — contract smoke test
    // -----------------------------------------------------------------------

    /**
     * GET 목록 조회 응답의 pages/items/nextCursor 구조를 고정한다.
     *
     * <p>WebMvcTest 슬라이스 컨텍스트는 SecurityConfig를 로드하지 않으므로
     * 기본 Spring Security 정책(anyRequest().authenticated())이 적용된다.
     * listPhotos 는 인증된 사용자로 호출하여 응답 구조를 검증한다.</p>
     */
    @Nested
    @DisplayName("listPhotos GET 응답 구조 smoke test")
    class ListPhotosSmoke {

        @Test
        @DisplayName("인증된 사용자로 GET 목록 조회 시 items/nextCursor/hasNext 필드를 반환한다")
        void listPhotos_with_auth_returns_cursor_fields() throws Exception {
            // Given
            given(photoQueryService.listPhotos(eq(UUID.fromString(RAID_ID)), any(), any(), any()))
                    .willReturn(new PhotoCursorResponse(List.of(), null, false));

            // When & Then
            mockMvc.perform(get("/api/v1/chat/raids/{raidId}/photos", RAID_ID)
                            .with(authentication(userAuth())))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.photos").isArray())
                    .andExpect(jsonPath("$.hasNext").isBoolean());
        }

        @Test
        @DisplayName("목록 조회 응답의 각 사진 항목에 uploaderNickname/canDelete 필드가 존재한다")
        void listPhotos_response_contains_uploader_and_canDelete_fields() throws Exception {
            // Given
            given(photoQueryService.listPhotos(eq(UUID.fromString(RAID_ID)), any(), any(), any()))
                    .willReturn(new PhotoCursorResponse(List.of(stubPhotoResponse()), null, false));

            // When & Then
            mockMvc.perform(get("/api/v1/chat/raids/{raidId}/photos", RAID_ID)
                            .with(authentication(userAuth())))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.photos[0].uploaderNickname").value("테스터"))
                    .andExpect(jsonPath("$.photos[0].canDelete").value(true));
        }
    }

    // -----------------------------------------------------------------------
    // delete 엔드포인트 contract
    // -----------------------------------------------------------------------

    /**
     * {@code DELETE /api/v1/chat/raids/{raidId}/photos/{photoId}} 성공/권한 실패/not found
     * 4 케이스를 contract 로 고정한다.
     */
    @Nested
    @DisplayName("DELETE /api/v1/chat/raids/{raidId}/photos/{photoId} contract")
    class Delete {

        @Test
        @DisplayName("인증된 사용자가 사진 삭제에 성공하면 204 No Content를 반환한다")
        void delete_photo_success_returns_204() throws Exception {
            // Given
            willDoNothing().given(photoDeleteService)
                    .delete(any(UUID.class), any(UUID.class), any(UUID.class), any());

            // When & Then
            mockMvc.perform(delete("/api/v1/chat/raids/{raidId}/photos/{photoId}", RAID_ID, PHOTO_ID)
                            .with(authentication(userAuth()))
                            .with(csrf()))
                    .andExpect(status().isNoContent());
        }

        @Test
        @DisplayName("게스트 principal 사용자는 403 CHAT_006을 반환한다")
        void delete_photo_guest_returns_403() throws Exception {
            // When & Then
            mockMvc.perform(delete("/api/v1/chat/raids/{raidId}/photos/{photoId}", RAID_ID, PHOTO_ID)
                            .with(authentication(guestAuth()))
                            .with(csrf()))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("CHAT_006"));
        }

        @Test
        @DisplayName("삭제 권한이 없으면 403 CHAT_016을 반환한다")
        void delete_photo_forbidden_returns_403() throws Exception {
            // Given
            willThrow(new BusinessException(ChatErrorCode.PHOTO_DELETE_FORBIDDEN))
                    .given(photoDeleteService)
                    .delete(any(UUID.class), any(UUID.class), any(UUID.class), any());

            // When & Then
            mockMvc.perform(delete("/api/v1/chat/raids/{raidId}/photos/{photoId}", RAID_ID, PHOTO_ID)
                            .with(authentication(userAuth()))
                            .with(csrf()))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("CHAT_016"));
        }

        @Test
        @DisplayName("존재하지 않는 사진은 404 CHAT_012를 반환한다")
        void delete_photo_not_found_returns_404() throws Exception {
            // Given
            willThrow(new BusinessException(ChatErrorCode.PHOTO_NOT_FOUND))
                    .given(photoDeleteService)
                    .delete(any(UUID.class), any(UUID.class), any(UUID.class), any());

            // When & Then
            mockMvc.perform(delete("/api/v1/chat/raids/{raidId}/photos/{photoId}", RAID_ID, PHOTO_ID)
                            .with(authentication(userAuth()))
                            .with(csrf()))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("CHAT_012"));
        }
    }
}
