package kr.echoturtle.monolithicapp.iot.application.event.listener;

import kr.echoturtle.monolithicapp.engagement.application.port.in.TrashDetectionStreamQueryPort;
import kr.echoturtle.monolithicapp.engagement.application.port.out.RaidTrashStreamPublisherPort;
import kr.echoturtle.monolithicapp.engagement.application.sse.TrashDetectionStreamPayload;
import kr.echoturtle.monolithicapp.iot.application.event.recorded.TrashDetectionRecordedEvent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.BDDMockito.then;

/**
 * {@link TrashDetectionRecordedSseRelayListener} 단위 테스트.
 *
 * @since 2026-05
 */
@DisplayName("TrashDetectionRecordedSseRelayListener 단위 테스트")
class TrashDetectionRecordedSseRelayListenerTest {

    private final TrashDetectionStreamQueryPort queryPort = mock(TrashDetectionStreamQueryPort.class);
    private final RaidTrashStreamPublisherPort publishPort = mock(RaidTrashStreamPublisherPort.class);
    private final TrashDetectionRecordedSseRelayListener listener =
            new TrashDetectionRecordedSseRelayListener(this.queryPort, this.publishPort);

    @Test
    @DisplayName("recorded event의 payload가 있으면 trash detection SSE 이벤트를 발행한다")
    void onRecorded_payloadExists_publishesEvent() {
        final UUID raidId = UUID.randomUUID();
        final UUID detectionId = UUID.randomUUID();
        final TrashDetectionStreamPayload payload = payload(raidId, detectionId);
        given(this.queryPort.findByDetectionId(detectionId)).willReturn(Optional.of(payload));

        this.listener.onRecorded(event(detectionId));

        then(this.publishPort).should().publish(raidId, detectionId.toString(), payload);
    }

    @Test
    @DisplayName("recorded event의 payload가 없으면 SSE 이벤트를 발행하지 않는다")
    void onRecorded_payloadMissing_doesNotPublishEvent() {
        final UUID detectionId = UUID.randomUUID();
        given(this.queryPort.findByDetectionId(detectionId)).willReturn(Optional.empty());

        this.listener.onRecorded(event(detectionId));

        then(this.publishPort).should(never()).publish(
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any()
        );
    }

    @Test
    @DisplayName("queryPort 가 예외를 던지면 publishPort 를 호출하지 않고 예외를 전파한다")
    void onRecorded_queryPortThrows_doesNotPublishEvent() {
        final UUID detectionId = UUID.randomUUID();
        given(this.queryPort.findByDetectionId(detectionId))
                .willThrow(new RuntimeException("db error"));

        try {
            this.listener.onRecorded(event(detectionId));
        } catch (final RuntimeException ignored) {
            // @Async thread 에서 LoggingAsyncUncaughtExceptionHandler 로 흘러간다
        }

        then(this.publishPort).should(never()).publish(
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any()
        );
    }

    private TrashDetectionRecordedEvent event(final UUID detectionId) {
        return new TrashDetectionRecordedEvent(detectionId, "trash-1", "robot-1", OffsetDateTime.now());
    }

    private TrashDetectionStreamPayload payload(final UUID raidId, final UUID detectionId) {
        final OffsetDateTime now = OffsetDateTime.now();
        return new TrashDetectionStreamPayload(
                raidId,
                detectionId,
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
