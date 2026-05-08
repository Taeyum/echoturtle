package kr.echoturtle.monolithicapp.chatmedia.photo.api;

import kr.echoturtle.monolithicapp.auth.infrastructure.security.FetchMetadataCsrfFilter;
import kr.echoturtle.monolithicapp.common.security.ExpireRefreshCookieProvider;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.GuestSessionFilter;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.JwtAuthFilter;
import kr.echoturtle.monolithicapp.chatmedia.error.ChatErrorCode;
import kr.echoturtle.monolithicapp.chatmedia.photo.application.PhotoBinaryService;
import kr.echoturtle.monolithicapp.chatmedia.photo.application.PhotoBinaryService.PhotoBinary;
import kr.echoturtle.monolithicapp.common.api.GlobalExceptionHandler;
import kr.echoturtle.monolithicapp.common.api.ProblemDetailFactory;
import kr.echoturtle.monolithicapp.common.config.ClockConfig;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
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

/**
 * {@link ChatPhotoBinaryController} binary 스트림 relay 엔드포인트 contract 테스트.
 *
 * <p>200(binary body + Content-Type + Cache-Control + ETag), 401(인증 누락), 404(사진 없음),
 * 403(RAID_ONLY 비참여자), 200(RAID_ONLY 참여자) 케이스를 검증한다.
 * {@link PhotoBinaryService}는 {@code @MockitoBean}으로 stub 처리한다.</p>
 *
 * @since 2026-04-26
 */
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

    private static final String RAID_ID  = "11111111-1111-1111-1111-111111111111";
    private static final String PHOTO_ID = "22222222-2222-2222-2222-222222222222";
    private static final String BASE_URL = "/api/v1/chat/raids/{raidId}/photos/{photoId}/binary";
    private static final byte[] SAMPLE_BYTES = "binary-image-data".getBytes();

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PhotoBinaryService photoBinaryService;

    @MockitoBean
    private ExpireRefreshCookieProvider expireRefreshCookieProvider;

    // -----------------------------------------------------------------------
    // 공통 헬퍼
    // -----------------------------------------------------------------------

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

    // -----------------------------------------------------------------------
    // 인증 누락 — 401
    // -----------------------------------------------------------------------

    /**
     * 인증 없이 binary 요청 시 401 을 반환하는지 검증한다.
     */
    @Nested
    @DisplayName("인증 누락 → 401")
    class Unauthenticated {

        @Test
        @DisplayName("인증 헤더 없이 binary 요청 시 401을 반환한다")
        void binary_without_authentication_returns_401() throws Exception {
            // When & Then
            mockMvc.perform(get(BASE_URL, RAID_ID, PHOTO_ID))
                    .andExpect(status().isUnauthorized());
        }
    }

    // -----------------------------------------------------------------------
    // 사진 없음 — 404
    // -----------------------------------------------------------------------

    /**
     * 사진이 존재하지 않을 때 404 를 반환하는지 검증한다.
     */
    @Nested
    @DisplayName("사진 없음 → 404")
    class PhotoNotFound {

        @Test
        @DisplayName("존재하지 않는 photoId 로 요청 시 404를 반환한다")
        void binary_for_nonexistent_photo_returns_404() throws Exception {
            // Given
            given(photoBinaryService.fetchBinary(
                    eq(UUID.fromString(RAID_ID)), eq(UUID.fromString(PHOTO_ID)), any(UUID.class)))
                    .willThrow(new BusinessException(ChatErrorCode.PHOTO_NOT_FOUND));

            // When & Then
            mockMvc.perform(get(BASE_URL, RAID_ID, PHOTO_ID)
                            .with(authentication(userAuth())))
                    .andExpect(status().isNotFound());
        }
    }

    // -----------------------------------------------------------------------
    // 저장소 장애 — 503
    // -----------------------------------------------------------------------

    /**
     * object storage 접근 장애가 발생할 때 503 을 반환하는지 검증한다.
     */
    @Nested
    @DisplayName("저장소 장애 → 503")
    class StorageUnavailable {

        @Test
        @DisplayName("사진 저장소 조회 실패 시 503을 반환한다")
        void binary_storage_unavailable_returns_503() throws Exception {
            // Given
            given(photoBinaryService.fetchBinary(
                    eq(UUID.fromString(RAID_ID)), eq(UUID.fromString(PHOTO_ID)), any(UUID.class)))
                    .willThrow(new BusinessException(ChatErrorCode.PHOTO_STORAGE_UNAVAILABLE));

            // When & Then
            mockMvc.perform(get(BASE_URL, RAID_ID, PHOTO_ID)
                            .with(authentication(userAuth())))
                    .andExpect(status().isServiceUnavailable());
        }
    }

    // -----------------------------------------------------------------------
    // PUBLIC 사진 + 인증된 사용자 — 200
    // -----------------------------------------------------------------------

    /**
     * PUBLIC 사진 binary 응답의 상태코드, Content-Type, Cache-Control, ETag 헤더를 고정한다.
     */
    @Nested
    @DisplayName("PUBLIC 사진 + 인증 사용자 → 200 + 헤더 검증")
    class PublicPhotoSuccess {

        @Test
        @DisplayName("PUBLIC 사진 요청 시 200과 binary body를 반환한다")
        void binary_public_photo_returns_200_with_body() throws Exception {
            // Given
            given(photoBinaryService.fetchBinary(
                    eq(UUID.fromString(RAID_ID)), eq(UUID.fromString(PHOTO_ID)), any(UUID.class)))
                    .willReturn(stubBinary());

            // When & Then
            mockMvc.perform(get(BASE_URL, RAID_ID, PHOTO_ID)
                            .with(authentication(userAuth())))
                    .andExpect(status().isOk())
                    .andExpect(content().bytes(SAMPLE_BYTES));
        }

        @Test
        @DisplayName("PUBLIC 사진 응답에 Content-Type 헤더가 존재한다")
        void binary_public_photo_has_content_type_header() throws Exception {
            // Given
            given(photoBinaryService.fetchBinary(
                    eq(UUID.fromString(RAID_ID)), eq(UUID.fromString(PHOTO_ID)), any(UUID.class)))
                    .willReturn(stubBinary());

            // When & Then
            mockMvc.perform(get(BASE_URL, RAID_ID, PHOTO_ID)
                            .with(authentication(userAuth())))
                    .andExpect(status().isOk())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.IMAGE_JPEG));
        }

        @Test
        @DisplayName("PUBLIC 사진 응답에 Cache-Control: private, max-age=86400 헤더가 존재한다")
        void binary_public_photo_has_cache_control_header() throws Exception {
            // Given
            given(photoBinaryService.fetchBinary(
                    eq(UUID.fromString(RAID_ID)), eq(UUID.fromString(PHOTO_ID)), any(UUID.class)))
                    .willReturn(stubBinary());

            // When & Then
            mockMvc.perform(get(BASE_URL, RAID_ID, PHOTO_ID)
                            .with(authentication(userAuth())))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Cache-Control", "max-age=86400, private"));
        }

        @Test
        @DisplayName("PUBLIC 사진 응답에 ETag 헤더가 photoId 기반으로 존재한다")
        void binary_public_photo_has_etag_header() throws Exception {
            // Given
            given(photoBinaryService.fetchBinary(
                    eq(UUID.fromString(RAID_ID)), eq(UUID.fromString(PHOTO_ID)), any(UUID.class)))
                    .willReturn(stubBinary());

            // When & Then
            mockMvc.perform(get(BASE_URL, RAID_ID, PHOTO_ID)
                            .with(authentication(userAuth())))
                    .andExpect(status().isOk())
                    .andExpect(header().string("ETag", "\"%s\"".formatted(PHOTO_ID)));
        }

        @Test
        @DisplayName("PUBLIC 사진 응답의 상태코드+body+Content-Type+Cache-Control+ETag 를 동시에 검증한다")
        void binary_public_photo_contract_full() throws Exception {
            // Given
            given(photoBinaryService.fetchBinary(
                    eq(UUID.fromString(RAID_ID)), eq(UUID.fromString(PHOTO_ID)), any(UUID.class)))
                    .willReturn(stubBinary());

            // When & Then
            mockMvc.perform(get(BASE_URL, RAID_ID, PHOTO_ID)
                            .with(authentication(userAuth())))
                    .andExpect(status().isOk())
                    .andExpect(content().bytes(SAMPLE_BYTES))
                    .andExpect(content().contentTypeCompatibleWith(MediaType.IMAGE_JPEG))
                    .andExpect(header().string("Cache-Control", "max-age=86400, private"))
                    .andExpect(header().string("ETag", "\"%s\"".formatted(PHOTO_ID)));
        }
    }

    // -----------------------------------------------------------------------
    // RAID_ONLY 비참여자 — 403
    // -----------------------------------------------------------------------

    /**
     * RAID_ONLY 사진에 비참여자가 접근할 때 403 을 반환하는지 검증한다.
     */
    @Nested
    @DisplayName("RAID_ONLY + 비참여자 → 403")
    class RaidOnlyForbidden {

        @Test
        @DisplayName("RAID_ONLY 사진에 비참여자 접근 시 403을 반환한다")
        void binary_raid_only_photo_returns_403_for_non_participant() throws Exception {
            // Given
            given(photoBinaryService.fetchBinary(
                    eq(UUID.fromString(RAID_ID)), eq(UUID.fromString(PHOTO_ID)), any(UUID.class)))
                    .willThrow(new BusinessException(ChatErrorCode.PHOTO_NOT_PARTICIPANT));

            // When & Then
            mockMvc.perform(get(BASE_URL, RAID_ID, PHOTO_ID)
                            .with(authentication(userAuth())))
                    .andExpect(status().isForbidden());
        }
    }

    // -----------------------------------------------------------------------
    // RAID_ONLY 참여자 — 200
    // -----------------------------------------------------------------------

    /**
     * RAID_ONLY 사진에 참여자가 접근할 때 200 을 반환하는지 검증한다.
     */
    @Nested
    @DisplayName("RAID_ONLY + 참여자 → 200")
    class RaidOnlyParticipantSuccess {

        @Test
        @DisplayName("RAID_ONLY 사진에 참여자 접근 시 200과 binary body를 반환한다")
        void binary_raid_only_photo_returns_200_for_participant() throws Exception {
            // Given
            given(photoBinaryService.fetchBinary(
                    eq(UUID.fromString(RAID_ID)), eq(UUID.fromString(PHOTO_ID)), any(UUID.class)))
                    .willReturn(stubBinary());

            // When & Then
            mockMvc.perform(get(BASE_URL, RAID_ID, PHOTO_ID)
                            .with(authentication(userAuth())))
                    .andExpect(status().isOk())
                    .andExpect(content().bytes(SAMPLE_BYTES));
        }
    }

    // -----------------------------------------------------------------------
    // InputStream stream relay 직접 검증
    // -----------------------------------------------------------------------

    /**
     * InputStream Mock 으로 stream relay 가 올바르게 동작하는지 검증한다.
     */
    @Nested
    @DisplayName("InputStream stream relay 검증")
    class StreamRelayVerification {

        @Test
        @DisplayName("PhotoBinaryService 로부터 받은 InputStream 내용이 그대로 응답 body 에 포함된다")
        void binary_stream_relay_returns_exact_stream_content() throws Exception {
            // Given
            final byte[] expectedBytes = "image-stream-content-abc".getBytes();
            final InputStream stream = new ByteArrayInputStream(expectedBytes);
            final PhotoBinary binary = new PhotoBinary(stream, "image/png", "\"test-etag\"");

            given(photoBinaryService.fetchBinary(
                    eq(UUID.fromString(RAID_ID)), eq(UUID.fromString(PHOTO_ID)), any(UUID.class)))
                    .willReturn(binary);

            // When & Then
            mockMvc.perform(get(BASE_URL, RAID_ID, PHOTO_ID)
                            .with(authentication(userAuth())))
                    .andExpect(status().isOk())
                    .andExpect(content().bytes(expectedBytes));
        }
    }
}
