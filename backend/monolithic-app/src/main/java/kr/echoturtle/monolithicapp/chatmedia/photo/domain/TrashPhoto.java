package kr.echoturtle.monolithicapp.chatmedia.photo.domain;

import kr.echoturtle.monolithicapp.common.trash.TrashReportType;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.UUID;

/**
 * 종류별 사진 link MongoDB Document.
 *
 * <p>chat photo 와 IoT detection photo 를 raid·trashType 단위로 연결하는 link/read document.
 * 기존 chat {@link Photo} 의 metadata (objectKey, visibility, contentType) 는 본 document 에
 * 복사하지 않고 {@code photoId} 로 reference 만 보관한다 — 조회 시 batch fetch.</p>
 *
 * <p>인덱스: {@code (raidId ASC, trashType ASC, _id DESC)} — raid·종류별 cursor pagination 최적화.</p>
 *
 * @since 2026-05-09
 */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Document(collection = "trash_photos")
@CompoundIndex(name = "raid_trashtype_id_desc", def = "{'raidId': 1, 'trashType': 1, '_id': -1}")
public class TrashPhoto {

    @Id
    private String id;

    private UUID raidId;

    /** chat Photo._id (UUIDv7 String) reference. */
    private String photoId;

    private TrashReportType trashType;

    @Nullable
    private UUID collectionEventId;

    @Nullable
    private UUID detectionId;

    private Instant linkedAt;

    @Builder
    private TrashPhoto(
            final String id,
            final UUID raidId,
            final String photoId,
            final TrashReportType trashType,
            @Nullable final UUID collectionEventId,
            @Nullable final UUID detectionId,
            final Instant linkedAt
    ) {
        this.id = id;
        this.raidId = raidId;
        this.photoId = photoId;
        this.trashType = trashType;
        this.collectionEventId = collectionEventId;
        this.detectionId = detectionId;
        this.linkedAt = linkedAt;
    }

    /**
     * 신규 link 를 생성하는 정적 factory 메서드.
     *
     * <p>{@code linkedAt} 은 호출 시점의 UTC 기준 현재 시각으로 초기화된다.</p>
     *
     * @param id                UUIDv7 문자열 ID
     * @param raidId            레이드 ID
     * @param photoId           참조할 chat Photo._id (UUIDv7 String)
     * @param trashType         사진 쓰레기 종류
     * @param collectionEventId 연관 수거 이벤트 ID (없으면 null)
     * @param detectionId       연관 IoT detection ID (없으면 null)
     * @return 생성된 TrashPhoto link 객체
     * @since 2026-05-09
     */
    public static TrashPhoto create(
            final String id,
            final UUID raidId,
            final String photoId,
            final TrashReportType trashType,
            @Nullable final UUID collectionEventId,
            @Nullable final UUID detectionId
    ) {
        return TrashPhoto.builder()
                .id(id)
                .raidId(raidId)
                .photoId(photoId)
                .trashType(trashType)
                .collectionEventId(collectionEventId)
                .detectionId(detectionId)
                .linkedAt(Instant.now())
                .build();
    }
}
