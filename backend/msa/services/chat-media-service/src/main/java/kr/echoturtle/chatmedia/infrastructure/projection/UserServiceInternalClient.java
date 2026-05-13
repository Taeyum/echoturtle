package kr.echoturtle.chatmedia.infrastructure.projection;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * user-service 내부 프로필 조회 client.
 *
 * @since 2026-05-13
 */
public interface UserServiceInternalClient {

    /**
     * 사용자 ID 목록으로 프로필 snapshot 을 조회한다.
     *
     * @param userIds 사용자 ID 목록
     * @return 프로필 snapshot 목록
     * @since 2026-05-13
     */
    List<UploaderProfileSnapshot> findAllByIdIn(Collection<UUID> userIds);
}
