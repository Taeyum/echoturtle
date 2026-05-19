package kr.echoturtle.chatmedia.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PresignedPutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link S3PresignerConfig} 의 split-horizon endpoint 분리 동작 단위 테스트.
 *
 * <p>{@code publicEndpoint} 가 설정되면 presigned URL 에 그 host 가 박히고,
 * 비어있으면 {@code endpoint} 로 fallback 되는지를 실제 발급된 URL 의 host 로 검증한다.</p>
 *
 * @since 2026-05-19
 */
@DisplayName("S3PresignerConfig — split-horizon endpoint")
class S3PresignerConfigTest {

    private final S3PresignerConfig config = new S3PresignerConfig();

    @Nested
    @DisplayName("presigned URL host 결정")
    class PresignHost {

        @Test
        @DisplayName("publicEndpoint 가 설정되면 presigned URL host 는 publicEndpoint 를 따른다")
        void publicEndpoint_setsPresignUrlHost() {
            final ChatMediaS3Properties props = new ChatMediaS3Properties(
                    "http://minio:9000",
                    "http://localhost:9100",
                    "us-east-1",
                    "chat-media",
                    300,
                    "test-key",
                    "test-secret"
            );

            final String url = generatePresignUrl(props);

            assertThat(url).startsWith("http://localhost:9100/chat-media/");
        }

        @Test
        @DisplayName("publicEndpoint 가 null 이면 endpoint 로 fallback")
        void publicEndpoint_null_fallsBackToEndpoint() {
            final ChatMediaS3Properties props = new ChatMediaS3Properties(
                    "http://minio:9000",
                    null,
                    "us-east-1",
                    "chat-media",
                    300,
                    "test-key",
                    "test-secret"
            );

            final String url = generatePresignUrl(props);

            assertThat(url).startsWith("http://minio:9000/chat-media/");
        }

        @Test
        @DisplayName("publicEndpoint 가 blank 이면 endpoint 로 fallback")
        void publicEndpoint_blank_fallsBackToEndpoint() {
            final ChatMediaS3Properties props = new ChatMediaS3Properties(
                    "http://minio:9000",
                    "   ",
                    "us-east-1",
                    "chat-media",
                    300,
                    "test-key",
                    "test-secret"
            );

            final String url = generatePresignUrl(props);

            assertThat(url).startsWith("http://minio:9000/chat-media/");
        }
    }

    private String generatePresignUrl(final ChatMediaS3Properties props) {
        final S3Presigner presigner = this.config.s3Presigner(props);
        try {
            final PutObjectRequest putReq = PutObjectRequest.builder()
                    .bucket(props.bucket())
                    .key("raids/r/photos/p.jpg")
                    .contentType("image/jpeg")
                    .build();
            final PutObjectPresignRequest preq = PutObjectPresignRequest.builder()
                    .signatureDuration(Duration.ofMinutes(5))
                    .putObjectRequest(putReq)
                    .build();
            final PresignedPutObjectRequest presigned = presigner.presignPutObject(preq);
            return presigned.url().toString();
        } finally {
            presigner.close();
        }
    }
}
