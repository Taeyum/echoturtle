package kr.echoturtle.chatmedia.application;

import kr.echoturtle.chatmedia.application.port.IssueIotMediaUploadUrlUseCase.IssueIotMediaUploadUrlCommand;
import kr.echoturtle.chatmedia.application.port.IssueIotMediaUploadUrlUseCase.IssueIotMediaUploadUrlResult;
import kr.echoturtle.chatmedia.application.port.PhotoStoragePort;
import kr.echoturtle.chatmedia.application.port.PhotoStoragePort.PresignResult;
import kr.echoturtle.chatmedia.error.ChatMediaErrorCode;
import kr.echoturtle.common.domain.UuidV7Generator;
import kr.echoturtle.common.web.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;

/**
 * IssueIotMediaUploadUrlService 단위 테스트.
 *
 * @since 2026-05
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("IssueIotMediaUploadUrlService")
class IssueIotMediaUploadUrlServiceTest {

    @Mock
    private PhotoStoragePort photoStoragePort;

    @Mock
    private UuidV7Generator uuidV7Generator;

    private IssueIotMediaUploadUrlService service;

    private static final String PHOTO_BASE_URL = "http://localhost:8080";
    private static final String ROBOT_ID = "turtle_small_001";

    @BeforeEach
    void setUp() {
        this.service = new IssueIotMediaUploadUrlService(photoStoragePort, uuidV7Generator, PHOTO_BASE_URL);
    }

    @Nested
    @DisplayName("issue — 성공")
    class IssueSuccess {

        @Test
        @DisplayName("Happy: 정상 요청 시 objectKey = iot/trash/{robotId}/{uuid}.jpg")
        void validJpeg_returnsCorrectObjectKey() {
            final UUID uuid = UUID.randomUUID();
            given(uuidV7Generator.next()).willReturn(uuid);
            given(photoStoragePort.presignPut(
                    eq("iot/trash/" + ROBOT_ID + "/" + uuid + ".jpg"),
                    eq("image/jpeg")
            )).willReturn(new PresignResult("https://s3.example.com/presigned", Instant.now().plusSeconds(300)));

            final IssueIotMediaUploadUrlResult result = service.issue(
                    new IssueIotMediaUploadUrlCommand(ROBOT_ID, "image/jpeg"));

            assertThat(result.objectKey()).isEqualTo("iot/trash/" + ROBOT_ID + "/" + uuid + ".jpg");
            assertThat(result.imageUrl()).contains("/api/v1/iot/media/binary?key=");
            assertThat(result.imageUrl()).contains("iot%2Ftrash%2F");
        }

        @ParameterizedTest
        @ValueSource(strings = {"image/jpeg", "image/png", "image/webp"})
        @DisplayName("Happy: 허용된 모든 contentType 에 대해 정상 처리")
        void allowedContentType_returns200(final String contentType) {
            final UUID uuid = UUID.randomUUID();
            given(uuidV7Generator.next()).willReturn(uuid);
            given(photoStoragePort.presignPut(anyString(), eq(contentType)))
                    .willReturn(new PresignResult("https://s3.example.com/presigned", Instant.now().plusSeconds(300)));

            final IssueIotMediaUploadUrlResult result = service.issue(
                    new IssueIotMediaUploadUrlCommand(ROBOT_ID, contentType));

            assertThat(result.objectKey()).startsWith("iot/trash/" + ROBOT_ID + "/");
        }

        @Test
        @DisplayName("Edge: robotId 에 하이픈/언더스코어 허용")
        void robotIdWithHyphenUnderscore_isAllowed() {
            final String robotId = "turtle-small_001";
            final UUID uuid = UUID.randomUUID();
            given(uuidV7Generator.next()).willReturn(uuid);
            given(photoStoragePort.presignPut(anyString(), anyString()))
                    .willReturn(new PresignResult("https://s3.example.com/presigned", Instant.now().plusSeconds(300)));

            final IssueIotMediaUploadUrlResult result = service.issue(
                    new IssueIotMediaUploadUrlCommand(robotId, "image/jpeg"));

            assertThat(result.objectKey()).contains(robotId);
        }

        @Test
        @DisplayName("Edge: imageUrl 에 PHOTO_BASE_URL prefix 가 포함된다")
        void imageUrl_containsBaseUrl() {
            final UUID uuid = UUID.randomUUID();
            given(uuidV7Generator.next()).willReturn(uuid);
            given(photoStoragePort.presignPut(anyString(), anyString()))
                    .willReturn(new PresignResult("https://s3.example.com/presigned", Instant.now().plusSeconds(300)));

            final IssueIotMediaUploadUrlResult result = service.issue(
                    new IssueIotMediaUploadUrlCommand(ROBOT_ID, "image/jpeg"));

            assertThat(result.imageUrl()).startsWith(PHOTO_BASE_URL);
        }
    }

    @Nested
    @DisplayName("issue — 실패")
    class IssueFailure {

        @Test
        @DisplayName("Negative: 미지원 contentType 시 IOT_MEDIA_CONTENT_TYPE_UNSUPPORTED")
        void unsupportedContentType_throws() {
            assertThatThrownBy(() -> service.issue(
                    new IssueIotMediaUploadUrlCommand(ROBOT_ID, "image/bmp")))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(ChatMediaErrorCode.IOT_MEDIA_CONTENT_TYPE_UNSUPPORTED));
        }

        @Test
        @DisplayName("Negative: robotId 에 특수문자 포함 시 IOT_MEDIA_REQUEST_INVALID")
        void robotIdWithSpecialChar_throws() {
            assertThatThrownBy(() -> service.issue(
                    new IssueIotMediaUploadUrlCommand("robot/../../etc", "image/jpeg")))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(ChatMediaErrorCode.IOT_MEDIA_REQUEST_INVALID));
        }

        @Test
        @DisplayName("Negative: 빈 robotId 시 IOT_MEDIA_REQUEST_INVALID")
        void blankRobotId_throws() {
            assertThatThrownBy(() -> service.issue(
                    new IssueIotMediaUploadUrlCommand("   ", "image/jpeg")))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(ChatMediaErrorCode.IOT_MEDIA_REQUEST_INVALID));
        }

        @Test
        @DisplayName("Negative: command null 시 NullPointerException")
        void nullCommand_throws() {
            assertThatThrownBy(() -> service.issue(null))
                    .isInstanceOf(NullPointerException.class);
        }
    }
}
