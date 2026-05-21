package kr.echoturtle.monolithicapp.crosscut.s3;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

import java.time.Duration;

/**
 * AWS SDK v2 S3Presigner 기반 Presigned URL 발급 구현체.
 *
 * <p>dev 및 prod 프로파일에서 활성화되며, {@code test} 프로파일이 함께 활성화된 경우에는
 * {@link S3PresignedUrlIssuerNoopStub}에 우선권을 넘긴다. 이는 {@code @SpringBootTest}가
 * {@code @ActiveProfiles("test")} + dev 설정 상속 패턴을 사용할 때 실제 S3/MinIO 엔드포인트
 * 연결을 방지하기 위함이다.</p>
 *
 * <p>dev 환경에서는 MinIO endpoint override가 적용되고, prod 환경에서는 AWS S3 기본
 * endpoint를 사용한다. endpoint/region 분기는 {@link S3Properties}와 {@link S3ClientConfig}에서
 * 처리되므로 이 구현체는 프로파일 차이를 알지 못한다.</p>
 *
 * @since 2026-04-24
 */
@Slf4j
@Component
@Profile({"dev & !test", "prod & !test"})
@RequiredArgsConstructor
public class S3PresignedUrlIssuerAwsImpl implements S3PresignedUrlIssuer {

    private final S3Presigner s3Presigner;
    private final S3Properties props;

    /**
     * 지정된 객체 키와 Content-Type에 대한 Presigned PUT URL을 발급한다.
     *
     * <p>{@code app.s3.presigned-ttl-seconds} 설정값을 기준으로 서명 만료 시간을 결정한다.
     * 파라미터로 전달된 {@code ttl}이 설정값보다 길면 설정값으로 제한된다.</p>
     *
     * @param objectKey   S3 객체 키 (예: {@code raids/{raidId}/photos/{uuidv7}.jpg})
     * @param contentType 업로드할 파일의 MIME 타입 (예: {@code image/jpeg})
     * @param ttl         URL 유효 기간 (설정된 최대 TTL을 초과하지 않도록 min 적용)
     * @return Presigned PUT URL, 객체 키, 실제 유효 시간(초)을 담은 응답 record
     * @since 2026-04-24
     */
    @Override
    public PresignedUploadUrl issueUploadUrl(final String objectKey, final String contentType, final Duration ttl) {
        final long effectiveTtlSeconds = Math.min(ttl.getSeconds(), this.props.presignedTtlSeconds());

        final PutObjectRequest putObjectRequest = PutObjectRequest.builder()
                .bucket(this.props.bucket())
                .key(objectKey)
                .contentType(contentType)
                .build();

        final PutObjectPresignRequest presignRequest = PutObjectPresignRequest.builder()
                .signatureDuration(Duration.ofSeconds(effectiveTtlSeconds))
                .putObjectRequest(putObjectRequest)
                .build();

        final String presignedUrl = this.s3Presigner.presignPutObject(presignRequest).url().toString();

        log.debug("[S3] Presigned PUT URL 발급 — bucket={}, objectKey={}, ttl={}s",
                this.props.bucket(), objectKey, effectiveTtlSeconds);

        return new PresignedUploadUrl(presignedUrl, objectKey, effectiveTtlSeconds);
    }
}
