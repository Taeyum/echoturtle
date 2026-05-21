package kr.echoturtle.monolithicapp.crosscut.s3;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * S3/MinIO 연결 설정을 바인딩하는 ConfigurationProperties.
 *
 * <p>dev 환경에서는 MinIO endpoint를 가리키고, prod 환경에서는 AWS S3를 가리킨다.
 * endpoint가 비어 있으면 AWS SDK 기본 endpoint를 사용한다.</p>
 *
 * @param endpoint               S3 호환 엔드포인트 URL (비어 있으면 AWS 기본 endpoint 사용)
 * @param region                 AWS 리전 코드 (예: {@code ap-northeast-2})
 * @param bucket                 대상 버킷 이름
 * @param accessKey              AWS/MinIO Access Key
 * @param secretKey              AWS/MinIO Secret Key
 * @param publicUrl              업로드 완료 후 공개 접근 URL 베이스 (CDN 또는 MinIO 주소)
 * @param presignedTtlSeconds    Presigned URL 유효 시간 (초)
 * @param pathStyleAccessEnabled MinIO 호환을 위한 Path-style Access 활성화 여부
 * @since 2026-04-24
 */
@ConfigurationProperties(prefix = "app.s3")
public record S3Properties(
        String endpoint,
        String region,
        String bucket,
        String accessKey,
        String secretKey,
        String publicUrl,
        long presignedTtlSeconds,
        boolean pathStyleAccessEnabled
) {}
