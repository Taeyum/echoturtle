package kr.echoturtle.monolithicapp.iot.application.service;

import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.crosscut.s3.S3Properties;
import kr.echoturtle.monolithicapp.iot.application.port.in.FetchIotMediaBinaryUseCase.IotMediaBinary;
import kr.echoturtle.monolithicapp.iot.error.IotErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import software.amazon.awssdk.awscore.exception.AwsServiceException;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.http.AbortableInputStream;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;

import java.io.ByteArrayInputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("FetchIotMediaBinaryService")
class FetchIotMediaBinaryServiceTest {

    @Mock
    private S3Client s3Client;

    private S3Properties s3Properties;
    private FetchIotMediaBinaryService sut;

    @BeforeEach
    void setUp() {
        this.s3Properties = new S3Properties(
                null, "ap-northeast-2", "echoturtle-media",
                "ak", "sk", "", 300L, false);
        this.sut = new FetchIotMediaBinaryService(s3Client, s3Properties);
    }

    @Test
    @DisplayName("정상 — iot/ prefix 객체는 stream + contentType 반환")
    void fetch_happyPath_returnsBinary() {
        final byte[] body = new byte[]{1, 2, 3};
        final GetObjectResponse response = GetObjectResponse.builder()
                .contentType("image/jpeg")
                .eTag("\"abc123\"")
                .build();
        final ResponseInputStream<GetObjectResponse> stream = new ResponseInputStream<>(
                response, AbortableInputStream.create(new ByteArrayInputStream(body)));
        when(s3Client.getObject(any(GetObjectRequest.class))).thenReturn(stream);

        final IotMediaBinary result = sut.fetch("iot/trash/turtle_small_001/uuid.jpg");

        assertThat(result.contentType()).isEqualTo("image/jpeg");
        assertThat(result.etag()).isEqualTo("\"abc123\"");
        assertThat(result.stream()).isNotNull();
    }

    @Test
    @DisplayName("contentType 응답 누락 시 확장자에서 추론")
    void fetch_inferContentTypeFromExtension() {
        final GetObjectResponse response = GetObjectResponse.builder().eTag("\"x\"").build();
        final ResponseInputStream<GetObjectResponse> stream = new ResponseInputStream<>(
                response, AbortableInputStream.create(new ByteArrayInputStream(new byte[]{})));
        when(s3Client.getObject(any(GetObjectRequest.class))).thenReturn(stream);

        final IotMediaBinary result = sut.fetch("iot/trash/r1/foo.png");

        assertThat(result.contentType()).isEqualTo("image/png");
    }

    @Test
    @DisplayName("iot/ prefix 가 아니면 IOT_MEDIA_OBJECT_KEY_INVALID")
    void fetch_wrongPrefix_throws() {
        assertThatThrownBy(() -> sut.fetch("raids/abc/photo.jpg"))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(IotErrorCode.IOT_MEDIA_OBJECT_KEY_INVALID);

        verify(s3Client, never()).getObject(any(GetObjectRequest.class));
    }

    @Test
    @DisplayName("경로 traversal(..) 포함 시 IOT_MEDIA_OBJECT_KEY_INVALID")
    void fetch_pathTraversal_throws() {
        assertThatThrownBy(() -> sut.fetch("iot/../etc/passwd"))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(IotErrorCode.IOT_MEDIA_OBJECT_KEY_INVALID);
    }

    @Test
    @DisplayName("blank objectKey 거부")
    void fetch_blank_throws() {
        assertThatThrownBy(() -> sut.fetch(""))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(IotErrorCode.IOT_MEDIA_OBJECT_KEY_INVALID);
    }

    @Test
    @DisplayName("S3 NoSuchKey 는 IOT_MEDIA_OBJECT_NOT_FOUND")
    void fetch_notFound_throws() {
        when(s3Client.getObject(any(GetObjectRequest.class)))
                .thenThrow(NoSuchKeyException.builder().message("not found").build());

        assertThatThrownBy(() -> sut.fetch("iot/trash/r1/x.jpg"))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(IotErrorCode.IOT_MEDIA_OBJECT_NOT_FOUND);
    }

    @Test
    @DisplayName("S3 일반 SdkException 은 IOT_MEDIA_STORAGE_UNAVAILABLE")
    void fetch_sdkException_throws() {
        when(s3Client.getObject(any(GetObjectRequest.class)))
                .thenThrow(AwsServiceException.builder().message("boom").build());

        assertThatThrownBy(() -> sut.fetch("iot/trash/r1/x.jpg"))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(IotErrorCode.IOT_MEDIA_STORAGE_UNAVAILABLE);
    }
}
