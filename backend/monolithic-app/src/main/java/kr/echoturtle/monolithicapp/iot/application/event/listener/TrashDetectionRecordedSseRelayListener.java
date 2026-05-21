package kr.echoturtle.monolithicapp.iot.application.event.listener;

import kr.echoturtle.monolithicapp.engagement.application.port.in.TrashDetectionStreamQueryPort;
import kr.echoturtle.monolithicapp.engagement.application.port.out.RaidTrashStreamPublisherPort;
import kr.echoturtle.monolithicapp.engagement.application.sse.TrashDetectionStreamPayload;
import kr.echoturtle.monolithicapp.iot.application.event.recorded.TrashDetectionRecordedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * 쓰레기 검출 recorded event 를 SSE stream 으로 relay 하는 listener.
 *
 * @since 2026-05
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TrashDetectionRecordedSseRelayListener {

    private final TrashDetectionStreamQueryPort queryPort;
    private final RaidTrashStreamPublisherPort publishPort;

    /**
     * PG commit 이후 발행된 쓰레기 검출 recorded event 를 SSE event 로 변환하여 발행한다.
     *
     * @param event 쓰레기 검출 recorded event
     * @since 2026-05
     */
    @Async("sseStreamExecutor")
    @EventListener
    public void onRecorded(final TrashDetectionRecordedEvent event) {
        final Optional<TrashDetectionStreamPayload> payload = this.queryPort.findByDetectionId(event.detectionId());
        if (payload.isEmpty()) {
            log.debug("SSE relay 대상 쓰레기 검출이 아님: detectionId={}", event.detectionId());
            return;
        }

        this.publishPort.publish(
                payload.get().raidId(),
                event.detectionId().toString(),
                payload.get()
        );
    }
}
