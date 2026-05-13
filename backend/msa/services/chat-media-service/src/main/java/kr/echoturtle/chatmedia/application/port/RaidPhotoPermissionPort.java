package kr.echoturtle.chatmedia.application.port;

import java.util.UUID;

/**
 * 레이드 사진 권한을 조회하는 port.
 *
 * <p>chat-media-service 는 engagement 도메인을 직접 참조하지 않고 projection 또는 내부 HTTP adapter 를 통해
 * 권한 snapshot 만 조회한다.</p>
 *
 * @since 2026-05-13
 */
public interface RaidPhotoPermissionPort {

    /**
     * 요청자의 레이드 사진 권한을 조회한다.
     *
     * @param raidId        레이드 ID
     * @param requesterId   요청자 ID
     * @param requesterRole 요청자 역할
     * @return 레이드 사진 권한
     * @since 2026-05-13
     */
    RaidPhotoPermission resolve(UUID raidId, UUID requesterId, String requesterRole);
}
