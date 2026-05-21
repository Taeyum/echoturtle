package kr.echoturtle.monolithicapp.engagement.infrastructure.stream.inmemory;

import kr.echoturtle.monolithicapp.engagement.application.sse.EmitterRegistry;
import kr.echoturtle.monolithicapp.engagement.application.sse.SseConnection;
import kr.echoturtle.monolithicapp.engagement.application.sse.TrashDetectionStreamPayload;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.BDDMockito.then;

/**
 * {@link InMemoryRaidTrashStreamPublisher} 단위 테스트.
 *
 * @since 2026-05
 */
@DisplayName("InMemoryRaidTrashStreamPublisher 단위 테스트")
class InMemoryRaidTrashStreamPublisherTest {

    private final EmitterRegistry registry = mock(EmitterRegistry.class);
    private final InMemoryRaidTrashStreamPublisher publisher = new InMemoryRaidTrashStreamPublisher(this.registry);

    @Test
    @DisplayName("publish는 레이드에 등록된 모든 연결에 trash-detected 이벤트를 전송한다")
    void publish_sendsEventToAllConnections() throws Exception {
        final UUID raidId = UUID.randomUUID();
        final TrashDetectionStreamPayload payload = payload(raidId);
        final SseConnection first = connection();
        final SseConnection second = connection();
        final UUID firstConnectionId = first.getConnectionId();
        final UUID secondConnectionId = second.getConnectionId();
        given(this.registry.getByRaidId(raidId)).willReturn(Map.of(
                firstConnectionId, first,
                secondConnectionId, second
        ));

        this.publisher.publish(raidId, payload.detectionId().toString(), payload);

        then(first).should().send(any(SseEmitter.SseEventBuilder.class));
        then(second).should().send(any(SseEmitter.SseEventBuilder.class));
        then(this.registry).should(never()).deregister(any(), any());
    }

    @Test
    @DisplayName("send IOException 발생 시 연결을 registry에서 제거하고 emitter를 완료한다")
    void publish_sendIOException_deregistersAndCompletesEmitter() throws Exception {
        final UUID raidId = UUID.randomUUID();
        final TrashDetectionStreamPayload payload = payload(raidId);
        final SseEmitter emitter = mock(SseEmitter.class);
        final SseConnection connection = connection(emitter);
        final UUID connectionId = connection.getConnectionId();
        given(this.registry.getByRaidId(raidId)).willReturn(Map.of(connectionId, connection));
        doThrow(new IOException("broken pipe")).when(connection).send(any(SseEmitter.SseEventBuilder.class));

        this.publisher.publish(raidId, payload.detectionId().toString(), payload);

        then(this.registry).should().deregister(raidId, connectionId);
        then(emitter).should().complete();
    }

    @Test
    @DisplayName("send IllegalStateException 발생 시 연결을 registry에서 제거하고 emitter를 완료한다")
    void publish_sendIllegalStateException_deregistersAndCompletesEmitter() throws Exception {
        final UUID raidId = UUID.randomUUID();
        final TrashDetectionStreamPayload payload = payload(raidId);
        final SseEmitter emitter = mock(SseEmitter.class);
        final SseConnection connection = connection(emitter);
        final UUID connectionId = connection.getConnectionId();
        given(this.registry.getByRaidId(raidId)).willReturn(Map.of(connectionId, connection));
        doThrow(new IllegalStateException("completed")).when(connection).send(any(SseEmitter.SseEventBuilder.class));

        this.publisher.publish(raidId, payload.detectionId().toString(), payload);

        then(this.registry).should().deregister(raidId, connectionId);
        then(emitter).should().complete();
    }

    @Test
    @DisplayName("빈 connections map 이면 send 와 deregister 를 모두 호출하지 않는다")
    void publish_noConnections_noSendAndNoDeregister() {
        final UUID raidId = UUID.randomUUID();
        final TrashDetectionStreamPayload payload = payload(raidId);
        given(this.registry.getByRaidId(raidId)).willReturn(Map.of());

        this.publisher.publish(raidId, payload.detectionId().toString(), payload);

        then(this.registry).should(never()).deregister(any(), any());
    }

    @Test
    @DisplayName("일부 연결의 send 실패가 다른 연결의 send 를 막지 않는다")
    void publish_partialFailure_otherConnectionsStillSend() throws Exception {
        final UUID raidId = UUID.randomUUID();
        final TrashDetectionStreamPayload payload = payload(raidId);
        final SseConnection failing = connection();
        final SseConnection healthy = connection();
        final UUID failingId = failing.getConnectionId();
        final UUID healthyId = healthy.getConnectionId();
        given(this.registry.getByRaidId(raidId)).willReturn(Map.of(
                failingId, failing,
                healthyId, healthy
        ));
        doThrow(new IOException("broken pipe")).when(failing).send(any(SseEmitter.SseEventBuilder.class));

        this.publisher.publish(raidId, payload.detectionId().toString(), payload);

        then(failing).should().send(any(SseEmitter.SseEventBuilder.class));
        then(healthy).should().send(any(SseEmitter.SseEventBuilder.class));
        then(this.registry).should().deregister(raidId, failingId);
        then(this.registry).should(never()).deregister(raidId, healthyId);
    }

    private SseConnection connection() {
        return connection(mock(SseEmitter.class));
    }

    private SseConnection connection(final SseEmitter emitter) {
        final SseConnection connection = mock(SseConnection.class);
        given(connection.getConnectionId()).willReturn(UUID.randomUUID());
        given(connection.getEmitter()).willReturn(emitter);
        return connection;
    }

    private TrashDetectionStreamPayload payload(final UUID raidId) {
        final OffsetDateTime now = OffsetDateTime.now();
        return new TrashDetectionStreamPayload(
                raidId,
                UUID.randomUUID(),
                1,
                "plastic",
                0.912,
                "DETECTED",
                now.minusSeconds(1),
                now,
                null
        );
    }
}
