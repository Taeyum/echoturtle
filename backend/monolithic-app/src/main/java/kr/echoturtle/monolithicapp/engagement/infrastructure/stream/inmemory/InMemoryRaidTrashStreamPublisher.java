package kr.echoturtle.monolithicapp.engagement.infrastructure.stream.inmemory;

import kr.echoturtle.monolithicapp.engagement.application.port.out.RaidTrashStreamPublisherPort;
import kr.echoturtle.monolithicapp.engagement.application.sse.EmitterRegistry;
import kr.echoturtle.monolithicapp.engagement.application.sse.SseConnection;
import kr.echoturtle.monolithicapp.engagement.application.sse.TrashDetectionStreamPayload;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.Map;
import java.util.UUID;

/**
 * 단일 pod in-memory SSE publisher.
 *
 * @since 2026-05
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class InMemoryRaidTrashStreamPublisher implements RaidTrashStreamPublisherPort {

    /** 쓰레기 검출 SSE event name 표준 (ADR §SSE event schema 의 wire identifier). */
    public static final String EVENT_NAME = "trash-detected";

    private final EmitterRegistry registry;

    @Override
    public void publish(final UUID raidId, final String eventId, final TrashDetectionStreamPayload payload) {
        final Map<UUID, SseConnection> connections = this.registry.getByRaidId(raidId);
        for (final SseConnection connection : connections.values()) {
            try {
                connection.send(SseEmitter.event()
                        .id(eventId)
                        .name(EVENT_NAME)
                        .data(payload));
            } catch (IOException | IllegalStateException e) {
                log.debug("SSE send 실패: raidId={}, connectionId={}, eventId={}, message={}",
                        raidId, connection.getConnectionId(), eventId, e.getMessage());
                this.registry.deregister(raidId, connection.getConnectionId());
                try {
                    connection.getEmitter().complete();
                } catch (Exception ignored) {
                    log.trace("SSE emitter complete ignored: raidId={}, connectionId={}",
                            raidId, connection.getConnectionId());
                }
            }
        }
    }
}
