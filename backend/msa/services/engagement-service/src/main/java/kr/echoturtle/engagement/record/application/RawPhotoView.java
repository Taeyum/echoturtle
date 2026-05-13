package kr.echoturtle.engagement.record.application;

import java.time.Instant;

/**
 * chat-media-service 에서 수신하는 사진 raw 데이터의 projection view 를 정의한다.
 *
 * <p>engagement read model projection 또는 chat-media internal HTTP 응답을
 * 동일 타입으로 처리하기 위한 내부 계약이다.
 * {@link RecordTrashPhotoMapper} 가 이 타입을 소비하여 응답 DTO 로 변환한다.</p>
 *
 * @param photoId     chat Photo._id (UUIDv7 String)
 * @param objectKey   S3 / MinIO object key
 * @param contentType MIME 타입
 * @param visibility  공개 범위 wire string ({@code PUBLIC} / {@code RAID_ONLY} 등)
 * @param uploadedAt  업로드 시각
 * @since 2026-05-12
 */
public record RawPhotoView(
        String photoId,
        String objectKey,
        String contentType,
        String visibility,
        Instant uploadedAt
) {
}
