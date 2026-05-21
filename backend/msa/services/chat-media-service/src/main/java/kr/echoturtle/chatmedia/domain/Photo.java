package kr.echoturtle.chatmedia.domain;

import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.UUID;

/**
 * 사진 MongoDB Document.
 *
 * <p>레이드(raidId)별 사진 메타데이터를 저장한다.
 * ID는 UUIDv7 문자열로 시간 순서를 보존하여 커서 페이지네이션에 활용한다.</p>
 *
 * <p>인덱스: {@code (raidId ASC, _id DESC)} — 레이드별 최신 사진 조회 최적화.</p>
 *
 * @since 2026-05-12
 */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Document(collection = "photos")
@CompoundIndex(name = "raid_id_id_desc", def = "{'raidId': 1, '_id': -1}")
public class Photo {

    @Id
    private String id;

    private UUID raidId;

    private UUID uploaderId;

    private String objectKey;

    private PhotoVisibility visibility;

    private long fileSize;

    private String contentType;

    private Instant uploadedAt;

    /** presign 후 클라이언트가 실제 업로드를 완료했는지 여부. */
    private boolean confirmed;

    private PhotoDeleteStatus deleteStatus;

    private UUID deletedBy;

    private Instant deletedAt;

    @Builder
    private Photo(
            final String id,
            final UUID raidId,
            final UUID uploaderId,
            final String objectKey,
            final PhotoVisibility visibility,
            final long fileSize,
            final String contentType,
            final Instant uploadedAt,
            final boolean confirmed,
            final PhotoDeleteStatus deleteStatus,
            final UUID deletedBy,
            final Instant deletedAt
    ) {
        this.id = id;
        this.raidId = raidId;
        this.uploaderId = uploaderId;
        this.objectKey = objectKey;
        this.visibility = visibility;
        this.fileSize = fileSize;
        this.contentType = contentType;
        this.uploadedAt = uploadedAt;
        this.confirmed = confirmed;
        this.deleteStatus = deleteStatus;
        this.deletedBy = deletedBy;
        this.deletedAt = deletedAt;
    }

    /**
     * Presign 단계에서 Photo 문서를 생성한다.
     *
     * <p>confirmed는 false로 초기화된다. 클라이언트 업로드 완료 후 {@link #confirm()}으로 확정해야 한다.</p>
     *
     * @param id          UUIDv7 문자열 ID
     * @param raidId      레이드 ID
     * @param uploaderId  업로더 사용자 ID
     * @param objectKey   S3 객체 키
     * @param visibility  공개 범위
     * @param contentType 파일 MIME 타입
     * @return 생성된 Photo 객체 (confirmed=false)
     * @since 2026-05-12
     */
    public static Photo createPending(
            final String id,
            final UUID raidId,
            final UUID uploaderId,
            final String objectKey,
            final PhotoVisibility visibility,
            final String contentType
    ) {
        return Photo.builder()
                .id(id)
                .raidId(raidId)
                .uploaderId(uploaderId)
                .objectKey(objectKey)
                .visibility(visibility)
                .fileSize(0L)
                .contentType(contentType)
                .uploadedAt(Instant.now())
                .confirmed(false)
                .deleteStatus(PhotoDeleteStatus.ACTIVE)
                .build();
    }

    /**
     * 업로드 완료를 확정한다.
     *
     * <p>confirmed를 true로 변경하여 조회 대상으로 노출시킨다.</p>
     *
     * @since 2026-05-12
     */
    public void confirm() {
        this.confirmed = true;
    }

    /**
     * 공개 범위가 레이드 참여자 한정인지 확인한다.
     *
     * @return 레이드 참여자 한정 공개이면 true
     * @since 2026-05-12
     */
    public boolean isRaidOnly() {
        return this.visibility == PhotoVisibility.RAID_ONLY;
    }

    /**
     * 사진이 사용자 조회 대상인지 확인한다.
     *
     * @return 삭제되지 않은 사진이면 true
     * @since 2026-05-13
     */
    public boolean isActive() {
        return this.deleteStatus == null || this.deleteStatus == PhotoDeleteStatus.ACTIVE;
    }

    /**
     * 사진을 soft delete 상태로 전환한다.
     *
     * <p>메타데이터는 즉시 조회에서 제외되고 object storage 삭제는 outbox worker 가 후속 처리한다.</p>
     *
     * @param requesterId 삭제 요청자 ID
     * @param now         삭제 요청 시각
     * @since 2026-05-13
     */
    public void markDeleteRequested(final UUID requesterId, final Instant now) {
        this.deleteStatus = PhotoDeleteStatus.DELETE_REQUESTED;
        this.deletedBy = requesterId;
        this.deletedAt = now;
    }
}
