package kr.echoturtle.chatmedia.infrastructure.projection;

import java.util.Optional;
import java.util.UUID;

/**
 * engagement-service 내부 권한 조회 client.
 *
 * <p>내부 API contract 가 고정되기 전까지는 projection miss 를 service degradation 으로 처리하도록
 * 빈 Optional 을 반환한다. 실제 HTTP adapter 는 동일 interface 를 유지한 채 교체한다.</p>
 *
 * @since 2026-05-13
 */
public interface EngagementInternalClientAdapter {

    /**
     * 레이드 사진 권한 snapshot 을 조회한다.
     *
     * @param raidId      레이드 ID
     * @param requesterId 요청자 ID
     * @return 권한 snapshot
     * @since 2026-05-13
     */
    Optional<EngagementPermissionSnapshot> findRaidPermission(UUID raidId, UUID requesterId);
}
