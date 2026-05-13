package kr.echoturtle.engagement.record.application.dto;

import kr.echoturtle.engagement.domain.TrashReportType;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * 완료된 official 레이드의 종류별 사진 cursor pagination 응답을 정의한다.
 *
 * <p>monolith {@code RecordTrashPhotoCursorResponse} 와 1:1 parity 를 유지하며,
 * frontend {@code RecordDetailPage.tsx} 가 기대하는 {@code imageUrl} / {@code thumbnailUrl}
 * 필드를 추가하여 FE↔BE contract drift 를 닫는다.</p>
 *
 * <p>{@code imageUrl} 은 chat-media-service 의 binary 조회 절대 path 이며,
 * {@code thumbnailUrl} 은 thumbnail 인프라 미도입 구간에서 null 을 반환한다.</p>
 *
 * @param raidId     레이드 ID
 * @param trashType  쓰레기 종류
 * @param photos     사진 목록
 * @param nextCursor 다음 페이지 커서 (마지막 페이지이면 null)
 * @param hasNext    다음 페이지 존재 여부
 * @since 2026-05-12
 */
public record RecordTrashPhotoCursorResponse(
        UUID raidId,
        TrashReportType trashType,
        List<TrashPhotoItem> photos,
        @Nullable String nextCursor,
        boolean hasNext
) {

    /**
     * 사진 단건 응답 항목을 정의한다.
     *
     * <p>{@code imageUrl} 은 BE 가 절대 path 로 조립하여 응답한다. FE 가 별도로 조립하지 않는다.</p>
     *
     * <p>{@code thumbnailUrl} 은 thumbnail 인프라 도입 전까지 null 이다.
     * 도입 후 형식 예시: {@code /api/v1/chat/raids/{raidId}/photos/{photoId}/binary?variant=thumbnail}</p>
     *
     * @param photoId      chat Photo._id (UUIDv7 String)
     * @param imageUrl     binary 조회 절대 path ({@code /api/v1/chat/raids/{raidId}/photos/{photoId}/binary})
     * @param thumbnailUrl thumbnail URL (thumbnail 인프라 미도입 시 null)
     * @param objectKey    S3 / MinIO object key (backwards-compatible 유지)
     * @param contentType  MIME 타입
     * @param visibility   공개 범위 wire string ({@code PUBLIC} / {@code RAID_ONLY} 등)
     * @param uploadedAt   업로드 시각
     * @since 2026-05-12
     */
    public record TrashPhotoItem(
            String photoId,
            String imageUrl,
            @Nullable String thumbnailUrl,
            String objectKey,
            String contentType,
            String visibility,
            Instant uploadedAt
    ) {
    }
}
