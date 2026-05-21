package kr.echoturtle.chatmedia.infrastructure.projection;

import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import java.util.UUID;

/**
 * 레이드 사진 권한 projection.
 *
 * <p>engagement-service 의 raid host / participation 이벤트를 chat-media 관점의 read model 로 보관한다.</p>
 *
 * @since 2026-05-13
 */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Document(collection = "raid_photo_permissions")
@CompoundIndex(name = "uniq_raid_user", def = "{'raidId': 1, 'userId': 1}", unique = true)
public class RaidPhotoPermissionProjection {

    @Id
    private String id;

    private UUID raidId;

    private UUID userId;

    private UUID hostUserId;

    private boolean participant;

    @Builder
    private RaidPhotoPermissionProjection(
            final String id,
            final UUID raidId,
            final UUID userId,
            final UUID hostUserId,
            final boolean participant
    ) {
        this.id = id;
        this.raidId = raidId;
        this.userId = userId;
        this.hostUserId = hostUserId;
        this.participant = participant;
    }
}
