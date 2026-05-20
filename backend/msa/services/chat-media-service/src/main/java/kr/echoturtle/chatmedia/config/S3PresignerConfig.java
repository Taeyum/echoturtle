package kr.echoturtle.chatmedia.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3ClientBuilder;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import java.net.URI;

/**
 * AWS SDK v2 S3 클라이언트 빈 설정.
 *
 * <p>presigned PUT URL 발급용 {@link S3Presigner} 와 binary 스트림 조회용 {@link S3Client} 두 빈을
 * 동일한 credential / region / endpoint 정책으로 생성한다.
 * endpoint 프로퍼티가 설정되면 MinIO/LocalStack 호환 모드(path-style 강제)로 동작하고,
 * 설정되지 않으면 AWS S3 기본 credential chain(IAM role, 환경 변수 등)을 사용한다.</p>
 *
 * @since 2026-05-14
 */
@Configuration
@EnableConfigurationProperties(ChatMediaS3Properties.class)
public class S3PresignerConfig {

    /**
     * S3Presigner 빈을 생성한다.
     *
     * <p>accessKey/secretKey 가 설정되면 StaticCredentialsProvider 를 사용하고,
     * 그렇지 않으면 DefaultCredentialsProvider 를 사용한다.
     * presigned URL 에 박힐 host 는 {@code public-endpoint} 우선, 없으면 {@code endpoint} 로 fallback —
     * browser 가 접근 가능한 host 를 분리 지정하기 위함 (split-horizon DNS).
     * presign endpoint 가 설정되면 path-style access 를 강제하여 MinIO/LocalStack 와 호환한다.</p>
     *
     * @param props S3 연결 설정 프로퍼티
     * @return 설정된 {@link S3Presigner}
     * @since 2026-05-14
     */
    @Bean
    public S3Presigner s3Presigner(final ChatMediaS3Properties props) {
        final AwsCredentialsProvider credentialsProvider = resolveCredentials(props);
        final Region region = Region.of(props.region());
        final String presignEndpoint = resolvePresignEndpoint(props);
        final boolean hasCustomEndpoint = presignEndpoint != null && !presignEndpoint.isBlank();

        final S3Configuration serviceConfig = S3Configuration.builder()
                .pathStyleAccessEnabled(hasCustomEndpoint)
                .build();

        final S3Presigner.Builder builder = S3Presigner.builder()
                .region(region)
                .credentialsProvider(credentialsProvider)
                .serviceConfiguration(serviceConfig);

        if (hasCustomEndpoint) {
            builder.endpointOverride(URI.create(presignEndpoint));
        }

        return builder.build();
    }

    /**
     * presigned URL 발급에 사용할 endpoint 를 결정한다.
     *
     * <p>{@code publicEndpoint} 가 명시되어 있으면 우선 사용, 없으면 {@code endpoint} 로 fallback.
     * docker-compose 환경에서 chat-media-service ↔ MinIO 내부 통신은 {@code minio:9000} 으로 하면서
     * browser 로 노출되는 presigned URL 만 {@code localhost:9100} 으로 발급하기 위한 분리 로직이다.</p>
     *
     * @param props S3 설정 프로퍼티
     * @return presigned URL endpoint (null 또는 blank 면 AWS 기본 endpoint 사용)
     * @since 2026-05-19
     */
    private static String resolvePresignEndpoint(final ChatMediaS3Properties props) {
        if (props.publicEndpoint() != null && !props.publicEndpoint().isBlank()) {
            return props.publicEndpoint();
        }
        return props.endpoint();
    }

    /**
     * S3Client 빈을 생성한다.
     *
     * <p>{@link S3Presigner} 와 동일한 credential / region / endpoint 정책을 사용한다.
     * 사진 binary 다운로드 (getObject) 등 sync API 호출에 사용된다.</p>
     *
     * @param props S3 연결 설정 프로퍼티
     * @return 설정된 {@link S3Client}
     * @since 2026-05-18
     */
    @Bean
    public S3Client s3Client(final ChatMediaS3Properties props) {
        final AwsCredentialsProvider credentialsProvider = resolveCredentials(props);
        final Region region = Region.of(props.region());
        final boolean hasCustomEndpoint = props.endpoint() != null && !props.endpoint().isBlank();

        final S3Configuration serviceConfig = S3Configuration.builder()
                .pathStyleAccessEnabled(hasCustomEndpoint)
                .build();

        final S3ClientBuilder builder = S3Client.builder()
                .region(region)
                .credentialsProvider(credentialsProvider)
                .serviceConfiguration(serviceConfig);

        if (hasCustomEndpoint) {
            builder.endpointOverride(URI.create(props.endpoint()));
        }

        return builder.build();
    }

    /**
     * accessKey/secretKey 존재 여부에 따라 자격증명 공급자를 선택한다.
     *
     * @param props S3 설정 프로퍼티
     * @return 자격증명 공급자
     */
    private AwsCredentialsProvider resolveCredentials(final ChatMediaS3Properties props) {
        if (props.accessKey() != null && !props.accessKey().isBlank()
                && props.secretKey() != null && !props.secretKey().isBlank()) {
            return StaticCredentialsProvider.create(
                    AwsBasicCredentials.create(props.accessKey(), props.secretKey())
            );
        }
        return DefaultCredentialsProvider.create();
    }
}
