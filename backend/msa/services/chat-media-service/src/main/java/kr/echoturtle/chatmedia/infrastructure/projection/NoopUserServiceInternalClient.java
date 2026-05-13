package kr.echoturtle.chatmedia.infrastructure.projection;

import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * user-service 내부 API 미연결 환경의 fallback client.
 *
 * @since 2026-05-13
 */
@Component
public class NoopUserServiceInternalClient implements UserServiceInternalClient {

    @Override
    public List<UploaderProfileSnapshot> findAllByIdIn(final Collection<UUID> userIds) {
        return List.of();
    }
}
