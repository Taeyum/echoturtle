package kr.echoturtle.monolithicapp.crosscut.s3;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3ClientBuilder;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import java.net.URI;

/**
 * AWS SDK v2 S3Client 및 S3Presigner Bean을 등록하는 설정 클래스.
 *
 * <p>{@code app.s3.*} 설정을 바인딩한 {@link S3Properties}를 기반으로 Bean을 구성한다.
 * {@code endpoint}가 비어 있지 않으면 {@code endpointOverride}를 적용하여 MinIO 등
 * S3 호환 스토리지를 지원한다.</p>
 *
 * @since 2026-04-24
 */
@Configuration
@EnableConfigurationProperties(S3Properties.class)
@RequiredArgsConstructor
public class S3ClientConfig {

    private final S3Properties props;

    /**
     * 동기 S3Client Bean을 생성한다.
     *
     * <p>endpoint가 비어 있지 않으면 endpointOverride를 적용하여 MinIO 등 외부 호환 스토리지를 지원한다.
     * pathStyleAccessEnabled가 true이면 버킷 이름을 경로에 포함하는 Path-style 방식을 사용한다.</p>
     *
     * @return 설정이 완료된 {@link S3Client} 인스턴스
     * @since 2026-04-24
     */
    @Bean
    public S3Client s3Client() {
        final StaticCredentialsProvider credentials = StaticCredentialsProvider.create(
                AwsBasicCredentials.create(this.props.accessKey(), this.props.secretKey())
        );
        final S3Configuration serviceConfig = S3Configuration.builder()
                .pathStyleAccessEnabled(this.props.pathStyleAccessEnabled())
                .build();

        final S3ClientBuilder builder = S3Client.builder()
                .region(Region.of(this.props.region()))
                .credentialsProvider(credentials)
                .serviceConfiguration(serviceConfig);

        if (this.props.endpoint() != null && !this.props.endpoint().isBlank()) {
            builder.endpointOverride(URI.create(this.props.endpoint()));
        }

        return builder.build();
    }

    /**
     * S3Presigner Bean을 생성한다.
     *
     * <p>Presigned URL 생성에만 사용된다. s3Client와 동일한 endpoint/region/credentials를 공유한다.
     * pathStyleAccessEnabled가 true이면 Path-style URL이 생성된다.</p>
     *
     * @return 설정이 완료된 {@link S3Presigner} 인스턴스
     * @since 2026-04-24
     */
    @Bean
    public S3Presigner s3Presigner() {
        final StaticCredentialsProvider credentials = StaticCredentialsProvider.create(
                AwsBasicCredentials.create(this.props.accessKey(), this.props.secretKey())
        );
        final S3Configuration serviceConfig = S3Configuration.builder()
                .pathStyleAccessEnabled(this.props.pathStyleAccessEnabled())
                .build();

        final S3Presigner.Builder builder = S3Presigner.builder()
                .region(Region.of(this.props.region()))
                .credentialsProvider(credentials)
                .serviceConfiguration(serviceConfig);

        final URI presignerEndpoint = this.resolvePresignerEndpoint();
        if (presignerEndpoint != null) {
            builder.endpointOverride(presignerEndpoint);
        }

        return builder.build();
    }

    /**
     * 브라우저가 실제 접근 가능한 Presigned URL host를 우선 사용한다.
     *
     * <p>dev 환경에서는 애플리케이션이 Docker 내부 host(minio:9000)로 MinIO에 붙더라도,
     * 브라우저는 해당 내부 DNS를 해석할 수 없다. presign 단계는 요청 Host가 서명에 포함되므로
     * 프런트에서 host만 치환하면 403(Signature mismatch)가 발생한다. 따라서 presigner 자체가
     * 외부 접근용 publicUrl 기준으로 URL을 서명해야 한다.</p>
     */
    private URI resolvePresignerEndpoint() {
        if (this.props.publicUrl() != null && !this.props.publicUrl().isBlank()) {
            return URI.create(this.props.publicUrl());
        }
        if (this.props.endpoint() != null && !this.props.endpoint().isBlank()) {
            return URI.create(this.props.endpoint());
        }
        return null;
    }
}
