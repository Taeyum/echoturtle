package kr.echoturtle.chatmedia.application.port;

import org.jspecify.annotations.Nullable;

import java.util.UUID;

/**
 * 레이드 사진 접근 권한을 표현한다.
 *
 * <p>삭제 권한 판단에 필요한 입력을 record 내부에 보관하여 호출자는 {@link #canDelete()} 만 호출한다.</p>
 *
 * @param raidId      레이드 ID
 * @param requesterId 요청자 ID
 * @param hostUserId  레이드 주최자 ID
 * @param uploaderId  사진 업로더 ID
 * @param participant 레이드 참여자 여부
 * @param admin       관리자 여부
 * @since 2026-05-13
 */
public record RaidPhotoPermission(
        UUID raidId,
        UUID requesterId,
        @Nullable UUID hostUserId,
        @Nullable UUID uploaderId,
        boolean participant,
        boolean admin
) {

    /**
     * 업로더 정보를 포함한 새 권한 객체를 반환한다.
     *
     * @param uploaderId 사진 업로더 ID
     * @return 업로더가 포함된 권한 객체
     * @since 2026-05-13
     */
    public RaidPhotoPermission withUploader(final UUID uploaderId) {
        return new RaidPhotoPermission(
                this.raidId,
                this.requesterId,
                this.hostUserId,
                uploaderId,
                this.participant,
                this.admin
        );
    }

    /**
     * RAID_ONLY 사진 조회 가능 여부를 판단한다.
     *
     * @return 참여자, 주최자, 관리자이면 true
     * @since 2026-05-13
     */
    public boolean canReadRaidOnly() {
        return this.participant || this.admin || isHost();
    }

    /**
     * 사진 삭제 가능 여부를 판단한다.
     *
     * @return 업로더, 주최자, 관리자이면 true
     * @since 2026-05-13
     */
    public boolean canDelete() {
        return this.admin || isUploader() || isHost();
    }

    private boolean isHost() {
        return this.hostUserId != null && this.hostUserId.equals(this.requesterId);
    }

    private boolean isUploader() {
        return this.uploaderId != null && this.uploaderId.equals(this.requesterId);
    }
}
