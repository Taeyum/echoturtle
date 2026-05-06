package kr.echoturtle.monolithicapp.engagement.application.port;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/**
 * Engagement 조회 응답에 필요한 사용자 nickname을 조회하는 port.
 *
 * <p>Engagement application layer는 사용자 저장소 구조를 직접 알지 않고,
 * creator 표시 이름에 필요한 최소 contract만 의존한다.</p>
 *
 * @since 2026-05-06
 */
public interface UserNicknameLookupPort {

    /**
     * 사용자 ID 목록에 해당하는 nickname을 조회한다.
     *
     * <p>조회되지 않거나 nickname이 없는 사용자는 결과 map에 포함하지 않는다.</p>
     *
     * @param userIds 조회할 사용자 ID 목록
     * @return 사용자 ID별 nickname map
     */
    Map<UUID, String> findNicknamesByUserIds(Collection<UUID> userIds);
}
