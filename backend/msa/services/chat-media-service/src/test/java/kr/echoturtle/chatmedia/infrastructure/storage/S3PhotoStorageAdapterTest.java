package kr.echoturtle.chatmedia.infrastructure.storage;

import kr.echoturtle.chatmedia.application.port.PhotoStoragePort.BinaryStream;
import kr.echoturtle.chatmedia.config.ChatMediaS3Properties;
import kr.echoturtle.chatmedia.error.ChatMediaErrorCode;
import kr.echoturtle.common.web.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.http.AbortableInputStream;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

/**
 * S3PhotoStorageAdapter 단위 테스트 (getBinary 분기 중심).
 *
 * <p>{@link S3Client} 를 Mockito 로 모킹하여 NoSuchKeyException / SdkClientException 시 도메인
 * 에러 변환을 검증한다. Testcontainers 미사용.</p>
 *
 * @since 2026-05-18
 */
@DisplayName("S3PhotoStorageAdapter getBinary")
class S3PhotoStorageAdapterTest {

    private S3Client s3Client;
    private S3PhotoStorageAdapter adapter;

    @BeforeEach
    void setUp() {
        final S3Presigner s3Presigner = mock(S3Presigner.class);
        this.s3Client = mock(S3Client.class);
        final ChatMediaS3Properties props = new ChatMediaS3Properties(
                "http://localhost:9000", null, "ap-northeast-2", "chat-media",
                3600, "key", "secret");
        this.adapter = new S3PhotoStorageAdapter(s3Presigner, this.s3Client, props);
    }

    @Nested
    @DisplayName("Happy")
    class HappyPath {

        @Test
        @DisplayName("S3 응답에서 etag 와 contentType 을 그대로 전달한다")
        void getBinary_success_returnsStream() throws IOException {
            final byte[] payload = {1, 2, 3, 4};
            final GetObjectResponse response = GetObjectResponse.builder()
                    .eTag("\"abc-etag\"")
                    .contentType("image/png")
                    .contentLength((long) payload.length)
                    .build();
            final ResponseInputStream<GetObjectResponse> stream = new ResponseInputStream<>(
                    response, AbortableInputStream.create(new ByteArrayInputStream(payload)));
            given(s3Client.getObject(any(GetObjectRequest.class))).willReturn(stream);

            final BinaryStream result = adapter.getBinary("raids/r/photos/p.png");

            assertThat(result.contentType()).isEqualTo("image/png");
            assertThat(result.etag()).isEqualTo("\"abc-etag\"");
            try (InputStream inStream = result.stream()) {
                assertThat(inStream.readAllBytes()).isEqualTo(payload);
            }
        }
    }

    @Nested
    @DisplayName("Negative")
    class NegativeCase {

        @Test
        @DisplayName("NoSuchKey 면 PHOTO_NOT_FOUND 을 던진다")
        void getBinary_noSuchKey_throwsNotFound() {
            given(s3Client.getObject(any(GetObjectRequest.class)))
                    .willThrow(NoSuchKeyException.builder().message("no such key").build());

            assertThatThrownBy(() -> adapter.getBinary("raids/missing.jpg"))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(ChatMediaErrorCode.PHOTO_NOT_FOUND));
        }

        @Test
        @DisplayName("SdkClientException 이면 PHOTO_STORAGE_UNAVAILABLE 을 던진다")
        void getBinary_sdkClientException_throwsUnavailable() {
            given(s3Client.getObject(any(GetObjectRequest.class)))
                    .willThrow(SdkClientException.create("network down"));

            assertThatThrownBy(() -> adapter.getBinary("raids/p.jpg"))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(ChatMediaErrorCode.PHOTO_STORAGE_UNAVAILABLE));
        }
    }
}
