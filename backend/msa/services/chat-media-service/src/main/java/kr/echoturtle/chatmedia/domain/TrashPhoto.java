package kr.echoturtle.chatmedia.domain;

import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.UUID;

/**
 * 종류별 사진 link MongoDB Document.
 *
 * <p>chat photo 와 IoT detection photo 를 raid·trashType 단위로 연결하는 link document.
 * 기존 chat {@link Photo} 의 metadata (objectKey, visibility, contentType) 는 본 document 에
 * 복사하지 않고 {@code photoId} 로 reference 만 보관한다 — 조회 시 batch fetch.</p>
 *
 * <p>인덱스:</p>
 * <ul>
 *   <li>{@code (raidId ASC, trashType ASC, _id DESC)} — raid·종류별 cursor pagination 최적화.</li>
 *   <li>{@code (raidId ASC, photoId ASC)} unique — 동일 레이드에서 photoId 중복 link 방지.</li>
 * </ul>
 *
 * @since 2026-05-12
 */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Document(collection = "trash_photos")
@CompoundIndexes({
        @CompoundIndex(name = "raid_trashtype_id_desc", def = "{'raidId': 1, 'trashType': 1, '_id': -1}"),
        @CompoundIndex(name = "uniq_raid_photo", def = "{'raidId': 1, 'photoId': 1}", unique = true)
})
public class TrashPhoto {

    @Id
    private String id;

    private UUID raidId;

    /** chat Photo._id (UUIDv7 String) reference. */
    private String photoId;

    private TrashType trashType;

    /** 연관 수거 이벤트 ID. 없으면 null. */
    private UUID collectionEventId;

    /** 연관 IoT detection ID. 없으면 null. */
    private UUID detectionId;

    private Instant linkedAt;

    @Builder
    private TrashPhoto(
            final String id,
            final UUID raidId,
            final String photoId,
            final TrashType trashType,
            final UUID collectionEventId,
            final UUID detectionId,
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
     * @param collectionEventId 연관 수거 이벤트 ID (없으면 null 허용)
     * @param detectionId       연관 IoT detection ID (없으면 null 허용)
     * @return 생성된 TrashPhoto link 객체
     * @since 2026-05-12
     */
    public static TrashPhoto create(
            final String id,
            final UUID raidId,
            final String photoId,
            final TrashType trashType,
            final UUID collectionEventId,
            final UUID detectionId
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
