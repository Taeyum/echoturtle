package kr.echoturtle.chatmedia.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * chat-media-service S3/MinIO 연결 설정 프로퍼티.
 *
 * <p>local 프로파일에서는 MinIO endpoint 를 지정하고,
 * prod 프로파일에서는 endpoint 를 null 로 두어 AWS S3 기본 credential chain 을 사용한다.</p>
 *
 * @param endpoint          S3 커스텀 엔드포인트 (MinIO 로컬 사용 시). null 이면 AWS 기본 엔드포인트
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
        String region,
        String bucket,
        int expirationSeconds,
        String accessKey,
        String secretKey
) {
}
