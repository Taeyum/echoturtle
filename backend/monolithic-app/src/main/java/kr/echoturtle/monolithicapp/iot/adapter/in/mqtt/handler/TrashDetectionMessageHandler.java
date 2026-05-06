package kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.handler;

import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.TrashDetectionPayload;
import kr.echoturtle.monolithicapp.iot.application.event.TrashDetectedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

/**
 * 쓰레기 검출 MQTT 메시지 핸들러 — DTO 를 Spring 이벤트로 변환하여 발행한다.
 *
 * <p>Spring {@link ApplicationEventPublisher} 를 통해 in-process 이벤트를 발행하고,
 * 실제 처리는 {@code @Async @EventListener} 로 위임하여 MQTT subscriber thread 를 즉시 해제한다.</p>
 *
 * @since 2026-05
 */
@Component
@RequiredArgsConstructor
public class TrashDetectionMessageHandler {

    private final ApplicationEventPublisher eventPublisher;

    /**
     * 쓰레기 검출 payload 를 {@link TrashDetectedEvent} 로 변환하여 발행한다.
     *
     * @param deviceId MQTT topic 에서 추출한 디바이스 식별자
     * @param payload  역직렬화된 IoT JSON payload
     * @since 2026-05
     */
    public void handle(final String deviceId, final TrashDetectionPayload payload) {
        this.eventPublisher.publishEvent(new TrashDetectedEvent(deviceId, payload));
    }
}
