package kr.echoturtle.chatmedia.application;

import kr.echoturtle.chatmedia.application.port.FetchIotMediaBinaryUseCase.IotMediaBinary;
import kr.echoturtle.chatmedia.application.port.PhotoStoragePort;
import kr.echoturtle.chatmedia.application.port.PhotoStoragePort.BinaryStream;
import kr.echoturtle.chatmedia.error.ChatMediaErrorCode;
import kr.echoturtle.common.web.BusinessException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.ByteArrayInputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

/**
 * FetchIotMediaBinaryService 단위 테스트.
 *
 * @since 2026-05
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("FetchIotMediaBinaryService")
class FetchIotMediaBinaryServiceTest {

    @Mock
    private PhotoStoragePort photoStoragePort;

    @InjectMocks
    private FetchIotMediaBinaryService service;

    private static final String VALID_KEY = "iot/trash/turtle_001/abc.jpg";

    @Nested
    @DisplayName("fetch — 성공")
    class FetchSuccess {

        @Test
        @DisplayName("Happy: iot/ prefix objectKey 로 S3 스트림 반환")
        void validKey_returnsBinary() {
            final ByteArrayInputStream stream = new ByteArrayInputStream(new byte[]{1, 2, 3});
            given(photoStoragePort.getBinary(VALID_KEY))
                    .willReturn(new BinaryStream(stream, "image/jpeg", "\"abc123\""));

            final IotMediaBinary result = service.fetch(VALID_KEY);

            assertThat(result.contentType()).isEqualTo("image/jpeg");
            assertThat(result.etag()).isEqualTo("\"abc123\"");
            assertThat(result.stream()).isSameAs(stream);
        }
    }

    @Nested
    @DisplayName("fetch — 실패: objectKey 검증")
    class FetchValidationFailure {

        @Test
        @DisplayName("Negative: null objectKey 시 NullPointerException")
        void nullKey_throwsNpe() {
            assertThatThrownBy(() -> service.fetch(null))
                    .isInstanceOf(NullPointerException.class);
        }

        @Test
        @DisplayName("Negative: 빈 objectKey 시 IOT_MEDIA_OBJECT_KEY_INVALID")
        void blankKey_throws() {
            assertThatThrownBy(() -> service.fetch("  "))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(ChatMediaErrorCode.IOT_MEDIA_OBJECT_KEY_INVALID));
        }

        @ParameterizedTest
        @ValueSource(strings = {"chat/photo/abc.jpg", "raids/abc/photos/img.jpg", "admin/secret"})
        @DisplayName("Negative: iot/ prefix 아닌 objectKey 시 IOT_MEDIA_OBJECT_KEY_INVALID")
        void wrongPrefix_throws(final String objectKey) {
            assertThatThrownBy(() -> service.fetch(objectKey))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(ChatMediaErrorCode.IOT_MEDIA_OBJECT_KEY_INVALID));
        }

        @ParameterizedTest
        @ValueSource(strings = {"iot/../etc/passwd", "iot//double-slash", "iot/trash/../../etc"})
        @DisplayName("Negative: 경로 traversal 의심 objectKey 시 IOT_MEDIA_OBJECT_KEY_INVALID")
        void pathTraversal_throws(final String objectKey) {
            assertThatThrownBy(() -> service.fetch(objectKey))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(ChatMediaErrorCode.IOT_MEDIA_OBJECT_KEY_INVALID));
        }
    }

    @Nested
    @DisplayName("fetch — 실패: S3 에러 변환")
    class FetchS3ErrorConversion {

        @Test
        @DisplayName("Negative: S3 객체 없음(PHOTO_NOT_FOUND) → IOT_MEDIA_OBJECT_NOT_FOUND 로 변환")
        void photoNotFound_convertedToIotNotFound() {
            given(photoStoragePort.getBinary(VALID_KEY))
                    .willThrow(new BusinessException(ChatMediaErrorCode.PHOTO_NOT_FOUND));

            assertThatThrownBy(() -> service.fetch(VALID_KEY))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(ChatMediaErrorCode.IOT_MEDIA_OBJECT_NOT_FOUND));
        }

        @Test
        @DisplayName("Negative: S3 저장소 오류(PHOTO_STORAGE_UNAVAILABLE) → IOT_MEDIA_STORAGE_UNAVAILABLE 로 변환")
        void storageUnavailable_convertedToIotStorageUnavailable() {
            given(photoStoragePort.getBinary(VALID_KEY))
                    .willThrow(new BusinessException(ChatMediaErrorCode.PHOTO_STORAGE_UNAVAILABLE));

            assertThatThrownBy(() -> service.fetch(VALID_KEY))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(ChatMediaErrorCode.IOT_MEDIA_STORAGE_UNAVAILABLE));
        }
    }
}
