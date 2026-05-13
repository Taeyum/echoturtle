package kr.echoturtle.chatmedia.application;

import java.util.Objects;
import java.util.UUID;

/**
 * 사진 삭제 요청 command.
 *
 * @param raidId        레이드 ID
 * @param photoId       사진 ID
 * @param requesterId   요청자 ID
 * @param requesterRole 요청자 역할
 * @since 2026-05-13
 */
public record PhotoDeleteCommand(
        UUID raidId,
        UUID photoId,
        UUID requesterId,
        String requesterRole
) {

    public PhotoDeleteCommand {
        Objects.requireNonNull(raidId, "raidId는 필수입니다");
        Objects.requireNonNull(photoId, "photoId는 필수입니다");
        Objects.requireNonNull(requesterId, "requesterId는 필수입니다");
    }
}
