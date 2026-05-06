package kr.echoturtle.monolithicapp.user.application;

import kr.echoturtle.monolithicapp.engagement.application.port.UserNicknameLookupPort;
import kr.echoturtle.monolithicapp.user.dto.UserResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Engagement module의 사용자 nickname 조회 port를 user module 조회 서비스로 구현한다.
 *
 * @since 2026-05-06
 */
@Component
@RequiredArgsConstructor
public class EngagementUserNicknameLookupAdapter implements UserNicknameLookupPort {

    private final UserService userService;

    @Override
    public Map<UUID, String> findNicknamesByUserIds(final Collection<UUID> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Map.of();
        }
        return this.userService.findByIdIn(userIds).values().stream()
                .filter(user -> user.nickname() != null)
                .collect(Collectors.toMap(UserResponse::id, UserResponse::nickname));
    }
}
