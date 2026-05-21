package kr.echoturtle.chatmedia.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * chat-media-service S3/MinIO 연결 설정 프로퍼티.
 *
 * <p>local 프로파일에서는 MinIO endpoint 를 지정하고,
 * prod 프로파일에서는 endpoint 를 null 로 두어 AWS S3 기본 credential chain 을 사용한다.</p>
 *
 * <p>{@code endpoint} 는 chat-media-service 가 직접 호출하는 server-side endpoint (예: docker 네트워크 내부 hostname),
 * {@code publicEndpoint} 는 presigned URL 에 박혀 browser/client 가 접근하는 공개 endpoint 이다.
 * Split-horizon DNS 환경 (docker-compose 의 minio 내부 hostname vs host 머신 localhost 매핑) 을 분리하기 위해
 * 두 endpoint 를 다르게 줄 수 있다. {@code publicEndpoint} 가 null/blank 이면 {@code endpoint} 로 fallback 한다.</p>
 *
 * @param endpoint          server-side S3 커스텀 엔드포인트 (MinIO 로컬 사용 시). null 이면 AWS 기본 엔드포인트
 * @param publicEndpoint    presigned URL 발급용 browser-visible 엔드포인트. null 이면 {@link #endpoint} 사용
 * @param region            AWS 리전 (예: ap-northeast-2)
 * @param bucket            업로드 대상 버킷 이름
 * @param expirationSeconds presigned URL 유효 기간 (초)
 * @param accessKey         액세스 키 ID (MinIO 또는 IAM user 사용 시). null 이면 기본 credential chain
 * @param secretKey         시크릿 액세스 키. null 이면 기본 credential chain
 * @since 2026-05-14
 */
@ConfigurationProperties(prefix = "chat-media.s3")
public record ChatMediaS3Properties(
        String endpoint,
        String publicEndpoint,
        String region,
        String bucket,
        int expirationSeconds,
        String accessKey,
        String secretKey
) {
}
