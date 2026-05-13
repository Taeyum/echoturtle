package kr.echoturtle.chatmedia.infrastructure.projection;

import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;

/**
 * engagement 내부 API 미연결 환경의 fallback client.
 *
 * @since 2026-05-13
 */
@Component
public class NoopEngagementInternalClientAdapter implements EngagementInternalClientAdapter {

    @Override
    public Optional<EngagementPermissionSnapshot> findRaidPermission(final UUID raidId, final UUID requesterId) {
        return Optional.empty();
    }
}
