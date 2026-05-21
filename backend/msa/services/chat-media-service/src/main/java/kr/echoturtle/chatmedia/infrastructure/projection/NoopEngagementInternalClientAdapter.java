package kr.echoturtle.chatmedia.infrastructure.projection;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;

/**
 * engagement 내부 API 미연결 환경의 fallback client.
 *
 * <p>{@code chat-media.engagement-service.enabled=false} 일 때만 활성화된다.
 * 기본값 (true) 에서는 {@link RestClientEngagementInternalClientAdapter} 가 우선한다.</p>
 *
 * @since 2026-05-13
 */
@Component
@ConditionalOnProperty(name = "chat-media.engagement-service.enabled", havingValue = "false")
public class NoopEngagementInternalClientAdapter implements EngagementInternalClientAdapter {

    @Override
    public Optional<EngagementPermissionSnapshot> findRaidPermission(final UUID raidId, final UUID requesterId) {
        return Optional.empty();
    }
}
