package kr.echoturtle.monolithicapp.engagement.application.port;

import kr.echoturtle.monolithicapp.common.trash.TrashReportType;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * 종류별 사진 read query port.
 *
 * <p>engagement 도메인이 chatmedia 도메인의 영속 구현에 직접 의존하지 않도록 격리한다.
 * 본 port 는 engagement 가 owner 이고 chatmedia 가 adapter 로 구현한다 — slice cycle 회피를 위해.</p>
 *
 * <p>port projection 은 chatmedia 내부 enum (예: PhotoVisibility) 을 노출하지 않고 wire string 으로만
 * 전달한다 — chatmedia 의존 제거 + DTO 직렬화에 충분.</p>
 *
 * @since 2026-05-09
 */
public interface RecordPhotoQueryPort {

    /**
     * 종류별 사진 cursor pagination 페이지를 조회한다.
     *
     * @param raidId    레이드 ID
     * @param trashType 사진 종류
     * @param cursor    마지막 link ID (UUIDv7 String). null 이면 첫 페이지
     * @param size      페이지 크기 (1..50)
     * @return cursor pagination 결과
     * @since 2026-05-09
     */
    RecordTrashPhotoPage query(UUID raidId, TrashReportType trashType, @Nullable String cursor, int size);

    /**
     * 종류별 link 총 개수를 반환한다 — collectionByType.photoCount 채움용.
     *
     * @param raidId    레이드 ID
     * @param trashType 사진 종류
     * @return link 총 개수
     * @since 2026-05-09
     */
    long count(UUID raidId, TrashReportType trashType);

    /**
     * cursor pagination 결과 페이지.
     *
     * @param photos     조회된 사진 view 목록
     * @param nextCursor 다음 페이지 커서 (hasNext=false 이면 null)
     * @param hasNext    다음 페이지 존재 여부
     * @since 2026-05-09
     */
    record RecordTrashPhotoPage(
            List<RecordTrashPhotoView> photos,
            @Nullable String nextCursor,
            boolean hasNext
    ) {
    }

    /**
     * 사진 단건 view — link metadata 와 chat photo metadata 를 합산한 read model.
     *
     * <p>visibility 는 chatmedia.photo.domain.PhotoVisibility enum 의 name() string 이다 — 본 port 는
     * chatmedia 도메인 enum 에 의존하지 않는다.</p>
     *
     * @param linkId      trash_photos._id (UUIDv7 String)
     * @param photoId     chat photo._id (UUIDv7 String)
     * @param objectKey   S3 객체 키
     * @param contentType MIME 타입
     * @param visibility  공개 범위 ({@code PUBLIC} / {@code RAID_ONLY} 등 enum name)
     * @param uploadedAt  사진 업로드 시각
     * @param linkedAt    link 생성 시각
     * @since 2026-05-09
     */
    record RecordTrashPhotoView(
            String linkId,
            String photoId,
            String objectKey,
            String contentType,
            String visibility,
            Instant uploadedAt,
            Instant linkedAt
    ) {
    }
}
