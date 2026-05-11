package kr.echoturtle.monolithicapp.engagement.dto;

import kr.echoturtle.monolithicapp.common.trash.TrashReportType;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * 완료된 official 레이드의 종류별 사진 cursor pagination 응답을 정의한다.
 *
 * <p>nextCursor 는 다음 페이지가 존재할 때만 non-null 값을 가진다.
 * hasNext=false 이면 nextCursor 는 null 이며, 더 이상 호출하지 않아도 된다.</p>
 *
 * @param raidId     레이드 ID
 * @param trashType  사진 쓰레기 종류
 * @param photos     조회된 사진 목록
 * @param nextCursor 다음 페이지 cursor (hasNext=false 이면 null)
 * @param hasNext    다음 페이지 존재 여부
 * @since 2026-05-09
 */
public record RecordTrashPhotoCursorResponse(
        UUID raidId,
        TrashReportType trashType,
        List<TrashPhotoItem> photos,
        @Nullable String nextCursor,
        boolean hasNext
) {

    /**
     * 사진 단건 응답 항목.
     *
     * <p>linkId (trash_photos._id) 는 frontend 에 노출하지 않는다.
     * cursor 는 상위 응답의 nextCursor 로만 전달된다.</p>
     *
     * @param photoId     chat Photo._id (UUIDv7 String)
     * @param objectKey   S3 객체 키
     * @param contentType MIME 타입
     * @param visibility  공개 범위 wire string ({@code PUBLIC} / {@code RAID_ONLY} 등 — frontend 자물쇠 아이콘 표시용)
     * @param uploadedAt  사진 업로드 시각
     * @since 2026-05-09
     */
    public record TrashPhotoItem(
            String photoId,
            String objectKey,
            String contentType,
            String visibility,
            Instant uploadedAt
    ) {
    }
}
