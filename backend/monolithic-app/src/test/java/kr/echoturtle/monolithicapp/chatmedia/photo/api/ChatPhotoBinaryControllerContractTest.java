package kr.echoturtle.monolithicapp.chatmedia.photo.api;

import kr.echoturtle.monolithicapp.auth.infrastructure.security.FetchMetadataCsrfFilter;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.GuestSessionFilter;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.JwtAuthFilter;
import kr.echoturtle.monolithicapp.chatmedia.error.ChatErrorCode;
import kr.echoturtle.monolithicapp.chatmedia.photo.application.PhotoBinaryService;
import kr.echoturtle.monolithicapp.chatmedia.photo.application.PhotoBinaryService.PhotoBinary;
import kr.echoturtle.monolithicapp.common.api.GlobalExceptionHandler;
import kr.echoturtle.monolithicapp.common.api.ProblemDetailFactory;
import kr.echoturtle.monolithicapp.common.config.ClockConfig;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.common.security.ExpireRefreshCookieProvider;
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
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
        controllers = ChatPhotoBinaryController.class,
        excludeFilters = {
                @ComponentScan.Filter(
                        type = FilterType.ASSIGNABLE_TYPE,
                        classes = {GuestSessionFilter.class, JwtAuthFilter.class, FetchMetadataCsrfFilter.class}
                )
        }
)
@Import({GlobalExceptionHandler.class, ProblemDetailFactory.class, ClockConfig.class, ProblemDetailFactory.class, ClockConfig.class})
class ChatPhotoBinaryControllerContractTest {

    private static final String RAID_ID = "11111111-1111-1111-1111-111111111111";
    private static final String PHOTO_ID = "22222222-2222-2222-2222-222222222222";
    private static final String BASE_URL = "/api/v1/chat/raids/{raidId}/photos/{photoId}/binary";
    private static final byte[] SAMPLE_BYTES = "binary-image-data".getBytes();

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PhotoBinaryService photoBinaryService;

    @MockitoBean
    private ExpireRefreshCookieProvider expireRefreshCookieProvider;

    private static UserAuthentication userAuth() {
        final UserPrincipal principal = new UserPrincipal(
                UUID.randomUUID(), "USER", "ACTIVE", null);
        return new UserAuthentication(principal);
    }

    private static PhotoBinary stubBinary() {
        final InputStream stream = new ByteArrayInputStream(SAMPLE_BYTES);
        final String etag = "\"%s\"".formatted(PHOTO_ID);
        return new PhotoBinary(stream, "image/jpeg", etag);
    }

    @Nested
    @DisplayName("Unauthenticated")
    class Unauthenticated {

        @Test
        @DisplayName("returns 401 without authentication")
        void binary_without_authentication_returns_401() throws Exception {
            mockMvc.perform(get(BASE_URL, RAID_ID, PHOTO_ID))
                    .andExpect(status().isUnauthorized());
        }
    }

    @Nested
    @DisplayName("Photo not found")
    class PhotoNotFound {

        @Test
        @DisplayName("returns 404 for nonexistent photo")
        void binary_for_nonexistent_photo_returns_404() throws Exception {
            given(photoBinaryService.fetchBinary(
                    eq(UUID.fromString(RAID_ID)), eq(UUID.fromString(PHOTO_ID)), any(UUID.class), any()))
                    .willThrow(new BusinessException(ChatErrorCode.PHOTO_NOT_FOUND));

            mockMvc.perform(get(BASE_URL, RAID_ID, PHOTO_ID)
                            .with(authentication(userAuth())))
                    .andExpect(status().isNotFound());
        }
    }

    // -----------------------------------------------------------------------
    // 저장소 장애 — 503
    // -----------------------------------------------------------------------

    @Nested
    @DisplayName("저장소 장애 → 503")
    class StorageUnavailable {

        @Test
        @DisplayName("사진 저장소 조회 실패 시 503을 반환한다")
        void binary_storage_unavailable_returns_503() throws Exception {
            given(photoBinaryService.fetchBinary(
                    eq(UUID.fromString(RAID_ID)), eq(UUID.fromString(PHOTO_ID)), any(UUID.class), any()))
                    .willThrow(new BusinessException(ChatErrorCode.PHOTO_STORAGE_UNAVAILABLE));

            mockMvc.perform(get(BASE_URL, RAID_ID, PHOTO_ID)
                            .with(authentication(userAuth())))
                    .andExpect(status().isServiceUnavailable());
        }
    }
    @Nested
    @DisplayName("Public photo success")
    class PublicPhotoSuccess {

        @Test
        @DisplayName("returns 200 with binary body")
        void binary_public_photo_returns_200_with_body() throws Exception {
            given(photoBinaryService.fetchBinary(
                    eq(UUID.fromString(RAID_ID)), eq(UUID.fromString(PHOTO_ID)), any(UUID.class), any()))
                    .willReturn(stubBinary());

            mockMvc.perform(get(BASE_URL, RAID_ID, PHOTO_ID)
                            .with(authentication(userAuth())))
                    .andExpect(status().isOk())
                    .andExpect(content().bytes(SAMPLE_BYTES));
        }

        @Test
        @DisplayName("returns content type header")
        void binary_public_photo_has_content_type_header() throws Exception {
            given(photoBinaryService.fetchBinary(
                    eq(UUID.fromString(RAID_ID)), eq(UUID.fromString(PHOTO_ID)), any(UUID.class), any()))
                    .willReturn(stubBinary());

            mockMvc.perform(get(BASE_URL, RAID_ID, PHOTO_ID)
                            .with(authentication(userAuth())))
                    .andExpect(status().isOk())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.IMAGE_JPEG));
        }

        @Test
        @DisplayName("returns cache control header")
        void binary_public_photo_has_cache_control_header() throws Exception {
            given(photoBinaryService.fetchBinary(
                    eq(UUID.fromString(RAID_ID)), eq(UUID.fromString(PHOTO_ID)), any(UUID.class), any()))
                    .willReturn(stubBinary());

            mockMvc.perform(get(BASE_URL, RAID_ID, PHOTO_ID)
                            .with(authentication(userAuth())))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Cache-Control", "max-age=86400, private"));
        }

        @Test
        @DisplayName("returns etag header")
        void binary_public_photo_has_etag_header() throws Exception {
            given(photoBinaryService.fetchBinary(
                    eq(UUID.fromString(RAID_ID)), eq(UUID.fromString(PHOTO_ID)), any(UUID.class), any()))
                    .willReturn(stubBinary());

            mockMvc.perform(get(BASE_URL, RAID_ID, PHOTO_ID)
                            .with(authentication(userAuth())))
                    .andExpect(status().isOk())
                    .andExpect(header().string("ETag", "\"%s\"".formatted(PHOTO_ID)));
        }

        @Test
        @DisplayName("returns full binary response contract")
        void binary_public_photo_contract_full() throws Exception {
            given(photoBinaryService.fetchBinary(
                    eq(UUID.fromString(RAID_ID)), eq(UUID.fromString(PHOTO_ID)), any(UUID.class), any()))
                    .willReturn(stubBinary());

            mockMvc.perform(get(BASE_URL, RAID_ID, PHOTO_ID)
                            .with(authentication(userAuth())))
                    .andExpect(status().isOk())
                    .andExpect(content().bytes(SAMPLE_BYTES))
                    .andExpect(content().contentTypeCompatibleWith(MediaType.IMAGE_JPEG))
                    .andExpect(header().string("Cache-Control", "max-age=86400, private"))
                    .andExpect(header().string("ETag", "\"%s\"".formatted(PHOTO_ID)));
        }
    }

    @Nested
    @DisplayName("Raid only forbidden")
    class RaidOnlyForbidden {

        @Test
        @DisplayName("returns 403 for non participant")
        void binary_raid_only_photo_returns_403_for_non_participant() throws Exception {
            given(photoBinaryService.fetchBinary(
                    eq(UUID.fromString(RAID_ID)), eq(UUID.fromString(PHOTO_ID)), any(UUID.class), any()))
                    .willThrow(new BusinessException(ChatErrorCode.PHOTO_NOT_PARTICIPANT));

            mockMvc.perform(get(BASE_URL, RAID_ID, PHOTO_ID)
                            .with(authentication(userAuth())))
                    .andExpect(status().isForbidden());
        }
    }

    @Nested
    @DisplayName("Raid only participant success")
    class RaidOnlyParticipantSuccess {

        @Test
        @DisplayName("returns 200 for participant")
        void binary_raid_only_photo_returns_200_for_participant() throws Exception {
            given(photoBinaryService.fetchBinary(
                    eq(UUID.fromString(RAID_ID)), eq(UUID.fromString(PHOTO_ID)), any(UUID.class), any()))
                    .willReturn(stubBinary());

            mockMvc.perform(get(BASE_URL, RAID_ID, PHOTO_ID)
                            .with(authentication(userAuth())))
                    .andExpect(status().isOk())
                    .andExpect(content().bytes(SAMPLE_BYTES));
        }
    }

    @Nested
    @DisplayName("Input stream relay")
    class StreamRelayVerification {

        @Test
        @DisplayName("returns exact stream content")
        void binary_stream_relay_returns_exact_stream_content() throws Exception {
            final byte[] expectedBytes = "image-stream-content-abc".getBytes();
            final InputStream stream = new ByteArrayInputStream(expectedBytes);
            final PhotoBinary binary = new PhotoBinary(stream, "image/png", "\"test-etag\"");

            given(photoBinaryService.fetchBinary(
                    eq(UUID.fromString(RAID_ID)), eq(UUID.fromString(PHOTO_ID)), any(UUID.class), any()))
                    .willReturn(binary);

            mockMvc.perform(get(BASE_URL, RAID_ID, PHOTO_ID)
                            .with(authentication(userAuth())))
                    .andExpect(status().isOk())
                    .andExpect(content().bytes(expectedBytes));
        }
    }
}
