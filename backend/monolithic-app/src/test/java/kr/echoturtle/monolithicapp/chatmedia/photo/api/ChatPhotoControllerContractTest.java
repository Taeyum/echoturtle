package kr.echoturtle.monolithicapp.chatmedia.photo.api;

import kr.echoturtle.monolithicapp.auth.infrastructure.security.FetchMetadataCsrfFilter;
import kr.echoturtle.monolithicapp.common.security.ExpireRefreshCookieProvider;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.GuestSessionFilter;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.JwtAuthFilter;
import kr.echoturtle.monolithicapp.chatmedia.error.ChatErrorCode;
import kr.echoturtle.monolithicapp.chatmedia.photo.api.dto.PhotoCursorResponse;
import kr.echoturtle.monolithicapp.chatmedia.photo.api.dto.PhotoResponse;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.chatmedia.photo.application.ChatMediaValidationException;
import kr.echoturtle.monolithicapp.chatmedia.photo.application.PhotoDeleteService;
import kr.echoturtle.monolithicapp.chatmedia.photo.application.PhotoQueryService;
import kr.echoturtle.monolithicapp.chatmedia.photo.application.PhotoUploadService;
import kr.echoturtle.monolithicapp.chatmedia.photo.domain.PhotoVisibility;
import kr.echoturtle.monolithicapp.common.api.GlobalExceptionHandler;
import kr.echoturtle.monolithicapp.common.api.ProblemDetailFactory;
import kr.echoturtle.monolithicapp.common.config.ClockConfig;
import kr.echoturtle.monolithicapp.common.security.GuestAuthentication;
import kr.echoturtle.monolithicapp.common.security.GuestPrincipal;
import kr.echoturtle.monolithicapp.common.security.UserAuthentication;
import kr.echoturtle.monolithicapp.common.security.UserPrincipal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@link ChatPhotoController} upload/list/delete 엔드포인트 contract 고정 테스트.
 *
 * <p>2026-05 Phase 8-B-2: presigned + confirm 2-단계 패턴이 multipart POST 1-단계로 통합된 후의 contract.
 * upload 응답의 photoId/imageUrl/visibility/uploadedAt 필드를 JsonPath 로 고정한다.</p>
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
    private static final String IMAGE_URL  =
            "http://localhost:8080/api/v1/chat/raids/" + RAID_ID + "/photos/" + PHOTO_ID + "/binary";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PhotoUploadService photoUploadService;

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

    private static MockMultipartFile stubMultipartFile() {
        // 정상 JPEG 헤더
        final byte[] body = new byte[256];
        body[0] = (byte) 0xFF; body[1] = (byte) 0xD8; body[2] = (byte) 0xFF;
        return new MockMultipartFile("file", "photo.jpg", "image/jpeg", body);
    }

    // -----------------------------------------------------------------------
    // upload (multipart POST) contract
    // -----------------------------------------------------------------------

    @Nested
    @DisplayName("upload 응답 contract — POST /api/v1/chat/raids/{raidId}/photos (multipart)")
    class UploadContract {

        @Test
        @DisplayName("[Happy] multipart 업로드 성공 시 201 Created + photoId/imageUrl/visibility 필드를 반환한다")
        void upload_returns_201_with_response_fields() throws Exception {
            given(photoUploadService.upload(
                    eq(UUID.fromString(RAID_ID)), any(UUID.class), eq(PhotoVisibility.PUBLIC), any()))
                    .willReturn(stubPhotoResponse());

            mockMvc.perform(multipart("/api/v1/chat/raids/{raidId}/photos", RAID_ID)
                            .file(stubMultipartFile())
                            .param("visibility", "PUBLIC")
                            .with(authentication(userAuth()))
                            .with(csrf()))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.photoId").value(PHOTO_ID))
                    .andExpect(jsonPath("$.imageUrl").value(IMAGE_URL))
                    .andExpect(jsonPath("$.visibility").value("PUBLIC"))
                    .andExpect(jsonPath("$.uploadedAt").exists())
                    .andExpect(jsonPath("$.uploaderNickname").value("테스터"))
                    .andExpect(jsonPath("$.canDelete").value(true));
        }

        @Test
        @DisplayName("[Negative] internal 필드(objectKey/uploaderId/contentType/raidId)는 응답에 노출되지 않는다")
        void upload_response_does_not_contain_internal_fields() throws Exception {
            given(photoUploadService.upload(
                    eq(UUID.fromString(RAID_ID)), any(UUID.class), eq(PhotoVisibility.PUBLIC), any()))
                    .willReturn(stubPhotoResponse());

            mockMvc.perform(multipart("/api/v1/chat/raids/{raidId}/photos", RAID_ID)
                            .file(stubMultipartFile())
                            .param("visibility", "PUBLIC")
                            .with(authentication(userAuth()))
                            .with(csrf()))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.objectKey").doesNotExist())
                    .andExpect(jsonPath("$.uploaderId").doesNotExist())
                    .andExpect(jsonPath("$.contentType").doesNotExist())
                    .andExpect(jsonPath("$.raidId").doesNotExist());
        }

        @Test
        @DisplayName("[Negative] 인증 없이 업로드 요청 시 401을 반환한다")
        void upload_without_authentication_returns_401() throws Exception {
            mockMvc.perform(multipart("/api/v1/chat/raids/{raidId}/photos", RAID_ID)
                            .file(stubMultipartFile())
                            .param("visibility", "PUBLIC")
                            .with(csrf()))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("[Negative] 게스트 principal 업로드는 403 CHAT_006을 반환한다")
        void upload_with_guest_returns_403() throws Exception {
            mockMvc.perform(multipart("/api/v1/chat/raids/{raidId}/photos", RAID_ID)
                            .file(stubMultipartFile())
                            .param("visibility", "PUBLIC")
                            .with(authentication(guestAuth()))
                            .with(csrf()))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("CHAT_006"));
        }

        @Test
        @DisplayName("[Negative] 파일 크기 초과는 CHAT_011 PHOTO_FILE_TOO_LARGE envelope 을 반환한다")
        void upload_file_too_large_returns_CHAT_011() throws Exception {
            willThrow(new ChatMediaValidationException(ChatErrorCode.PHOTO_FILE_TOO_LARGE, "too big"))
                    .given(photoUploadService).upload(any(), any(), any(), any());

            mockMvc.perform(multipart("/api/v1/chat/raids/{raidId}/photos", RAID_ID)
                            .file(stubMultipartFile())
                            .param("visibility", "PUBLIC")
                            .with(authentication(userAuth()))
                            .with(csrf()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("CHAT_011"));
        }

        @Test
        @DisplayName("[Negative] MIME spoofing 거부는 CHAT_018 PHOTO_MIME_INVALID envelope 을 반환한다 (HTTP 415)")
        void upload_invalid_mime_returns_CHAT_018() throws Exception {
            willThrow(new ChatMediaValidationException(ChatErrorCode.PHOTO_MIME_INVALID, "GIF rejected"))
                    .given(photoUploadService).upload(any(), any(), any(), any());

            mockMvc.perform(multipart("/api/v1/chat/raids/{raidId}/photos", RAID_ID)
                            .file(stubMultipartFile())
                            .param("visibility", "PUBLIC")
                            .with(authentication(userAuth()))
                            .with(csrf()))
                    .andExpect(status().isUnsupportedMediaType())
                    .andExpect(jsonPath("$.code").value("CHAT_018"));
        }
    }

    // -----------------------------------------------------------------------
    // listPhotos GET — contract smoke test
    // -----------------------------------------------------------------------

    @Nested
    @DisplayName("listPhotos GET 응답 구조 smoke test")
    class ListPhotosSmoke {

        @Test
        @DisplayName("인증된 사용자로 GET 목록 조회 시 photos/hasNext 필드를 반환한다")
        void listPhotos_with_auth_returns_cursor_fields() throws Exception {
            given(photoQueryService.listPhotos(eq(UUID.fromString(RAID_ID)), any(), any(), any()))
                    .willReturn(new PhotoCursorResponse(List.of(), null, false));

            mockMvc.perform(get("/api/v1/chat/raids/{raidId}/photos", RAID_ID)
                            .with(authentication(userAuth())))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.photos").isArray())
                    .andExpect(jsonPath("$.hasNext").isBoolean());
        }

        @Test
        @DisplayName("목록 조회 응답의 각 사진 항목에 uploaderNickname/canDelete 필드가 존재한다")
        void listPhotos_response_contains_uploader_and_canDelete_fields() throws Exception {
            given(photoQueryService.listPhotos(eq(UUID.fromString(RAID_ID)), any(), any(), any()))
                    .willReturn(new PhotoCursorResponse(List.of(stubPhotoResponse()), null, false));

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

    @Nested
    @DisplayName("DELETE /api/v1/chat/raids/{raidId}/photos/{photoId} contract")
    class Delete {

        @Test
        @DisplayName("인증된 사용자가 사진 삭제에 성공하면 204 No Content를 반환한다")
        void delete_photo_success_returns_204() throws Exception {
            willDoNothing().given(photoDeleteService)
                    .delete(any(UUID.class), any(UUID.class), any(UUID.class), any());

            mockMvc.perform(delete("/api/v1/chat/raids/{raidId}/photos/{photoId}", RAID_ID, PHOTO_ID)
                            .with(authentication(userAuth()))
                            .with(csrf()))
                    .andExpect(status().isNoContent());
        }

        @Test
        @DisplayName("게스트 principal 사용자는 403 CHAT_006을 반환한다")
        void delete_photo_guest_returns_403() throws Exception {
            mockMvc.perform(delete("/api/v1/chat/raids/{raidId}/photos/{photoId}", RAID_ID, PHOTO_ID)
                            .with(authentication(guestAuth()))
                            .with(csrf()))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("CHAT_006"));
        }

        @Test
        @DisplayName("삭제 권한이 없으면 403 CHAT_016을 반환한다")
        void delete_photo_forbidden_returns_403() throws Exception {
            willThrow(new BusinessException(ChatErrorCode.PHOTO_DELETE_FORBIDDEN))
                    .given(photoDeleteService)
                    .delete(any(UUID.class), any(UUID.class), any(UUID.class), any());

            mockMvc.perform(delete("/api/v1/chat/raids/{raidId}/photos/{photoId}", RAID_ID, PHOTO_ID)
                            .with(authentication(userAuth()))
                            .with(csrf()))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("CHAT_016"));
        }

        @Test
        @DisplayName("존재하지 않는 사진은 404 CHAT_012를 반환한다")
        void delete_photo_not_found_returns_404() throws Exception {
            willThrow(new BusinessException(ChatErrorCode.PHOTO_NOT_FOUND))
                    .given(photoDeleteService)
                    .delete(any(UUID.class), any(UUID.class), any(UUID.class), any());

            mockMvc.perform(delete("/api/v1/chat/raids/{raidId}/photos/{photoId}", RAID_ID, PHOTO_ID)
                            .with(authentication(userAuth()))
                            .with(csrf()))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("CHAT_012"));
        }
    }
}
