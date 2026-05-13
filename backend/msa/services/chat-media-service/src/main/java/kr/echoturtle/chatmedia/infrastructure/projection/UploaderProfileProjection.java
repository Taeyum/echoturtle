package kr.echoturtle.chatmedia.infrastructure.projection;

import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.util.UUID;

/**
 * 업로더 프로필 projection.
 *
 * @since 2026-05-13
 */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Document(collection = "uploader_profiles")
public class UploaderProfileProjection {

    @Id
    private String id;

    @Indexed(unique = true)
    private UUID userId;

    private String nickname;

    private String profileImageUrl;

    private long version;

    @Builder
    private UploaderProfileProjection(
            final String id,
            final UUID userId,
            final String nickname,
            final String profileImageUrl,
            final long version
    ) {
        this.id = id;
        this.userId = userId;
        this.nickname = nickname;
        this.profileImageUrl = profileImageUrl;
        this.version = version;
    }

    /**
     * API 응답용 snapshot 으로 변환한다.
     *
     * @return 업로더 프로필 snapshot
     * @since 2026-05-13
     */
    public UploaderProfileSnapshot toSnapshot() {
        return new UploaderProfileSnapshot(this.userId, this.nickname, this.profileImageUrl, this.version);
    }
}
