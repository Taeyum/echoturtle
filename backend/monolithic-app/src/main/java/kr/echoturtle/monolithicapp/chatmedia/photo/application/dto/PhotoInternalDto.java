package kr.echoturtle.monolithicapp.chatmedia.photo.application.dto;

import kr.echoturtle.monolithicapp.chatmedia.photo.domain.PhotoVisibility;

import java.time.Instant;
import java.util.UUID;

/**
 * 사진 내부 전달 객체.
 *
 * <p>Application 계층 내부에서 Photo 도메인 정보를 전달한다.
 * 도메인 타입을 그대로 유지하여 변환 비용을 최소화한다.</p>
 *
 * @param photoId     사진 ID (UUIDv7 문자열, 커서로 활용 가능)
 * @param raidId      레이드 ID
 * @param uploaderId  업로더 사용자 ID
 * @param objectKey   S3 객체 키
 * @param contentType 파일 MIME 타입
 * @param visibility  공개 범위
 * @param uploadedAt  업로드 일시
 * @since 2026-04-26
 */
public record PhotoInternalDto(
        String photoId,
        UUID raidId,
        UUID uploaderId,
        String objectKey,
        String contentType,
        PhotoVisibility visibility,
        Instant uploadedAt
) {
}
