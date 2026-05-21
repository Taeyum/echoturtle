package kr.echoturtle.engagement.infrastructure.kafka;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import kr.echoturtle.common.event.TurtleEventTypes;
import kr.echoturtle.common.event.TurtleTopics;
import kr.echoturtle.common.event.payload.TrashDetectionRecordedPayload;
import kr.echoturtle.engagement.application.sse.EmitterRegistry;
import kr.echoturtle.engagement.application.sse.SseConnection;
import kr.echoturtle.engagement.application.sse.SseMetrics;
import kr.echoturtle.engagement.application.sse.TrashDetectionStreamPayload;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.Map;
import java.util.UUID;

/**
 * {@code turtle.trash.detection.recorded.v1} 토픽 SSE broadcast consumer.
 *
 * <p>robot-collection-service 가 TrashDetection PG 저장 완료 후 발행하는 이벤트를 consume하여
 * {@link EmitterRegistry}에 등록된 해당 레이드의 SSE 구독자 전체에게 fan-out한다.</p>
 *
 * <p><b>단일 Pod MVP 전제</b>: EmitterRegistry 가 in-memory이므로 같은 Pod 에 연결된 구독자에게만
 * 전달된다. 멀티 Pod 확장 시 Redis Pub/Sub / Kafka fan-out 후속 작업이 필요하다.</p>
 *
 * <p><b>Header 검증</b>: {@code ce_source} 와 {@code ce_type} 이 모두 일치하는 이벤트만 처리한다.
 * 불일치 또는 누락 시 warn 로그 후 ack 처리하여 재처리 루프를 방지한다.</p>
 *
 * <p>SSE broadcast 실패(IOException / IllegalStateException)는 개별 연결 제거로 처리하며
 * ack는 정상 수행한다. DB에 의존하지 않으므로 재시도 없이 best-effort fan-out이다.</p>
 *
 * @since 2026-05
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TrashDetectionSseConsumer {

    /** 허용하는 ce_source — robot-collection-service. */
    private static final String EXPECTED_SOURCE = "/turtle/robot-collection-service";

    /** 허용하는 ce_type. */
    private static final String EXPECTED_TYPE = TurtleEventTypes.TRASH_DETECTION_RECORDED_V1;

    /** SSE event name 와이어 식별자 — FE 계약. */
    public static final String EVENT_NAME = "trash-detected";

    private final ObjectMapper objectMapper;
    private final EmitterRegistry emitterRegistry;
    private final SseMetrics sseMetrics;

    /**
     * {@code turtle.trash.detection.recorded.v1} 토픽 Kafka listener.
     *
     * <p>ack는 정상 처리 및 영구 skip 시 즉시 호출한다.
     * SSE broadcast 실패는 ack에 영향을 주지 않는다(best-effort fan-out).</p>
     *
     * @param payload   Kafka 메시지 페이로드 (CloudEvents envelope JSON)
     * @param ceSource  CloudEvents ce_source 헤더. null 허용
     * @param ceType    CloudEvents ce_type 헤더. null 허용
     * @param ack       offset commit acknowledgment
     * @since 2026-05
     */
    @KafkaListener(
            topics = TurtleTopics.TRASH_DETECTION_RECORDED_V1,
            groupId = "engagement-service-sse",
            autoStartup = "${echoturtle.event.kafka.consumer.enabled:false}"
    )
    public void onTrashDetectionRecorded(
            @Payload final String payload,
            @Header(value = "ce_source", required = false) final String ceSource,
            @Header(value = "ce_type", required = false) final String ceType,
            final Acknowledgment ack
    ) {
        try {
            this.process(payload, ceSource, ceType);
        } finally {
            ack.acknowledge();
        }
    }

    /**
     * 이벤트 본 처리 로직.
     *
     * <p>header/payload 검증 → TrashDetectionStreamPayload 변환 → EmitterRegistry broadcast 순서로 처리한다.</p>
     *
     * @param payload  CloudEvents envelope JSON 문자열
     * @param ceSource CloudEvents ce_source 헤더 값. null 허용
     * @param ceType   CloudEvents ce_type 헤더 값. null 허용
     * @since 2026-05
     */
    public void process(final String payload, final String ceSource, final String ceType) {
        if (!EXPECTED_SOURCE.equals(ceSource)) {
            log.warn("trash detection SSE — ce_source 불일치 skip: expected={}, actual={}", EXPECTED_SOURCE, ceSource);
            return;
        }
        if (!EXPECTED_TYPE.equals(ceType)) {
            log.warn("trash detection SSE — ce_type 불일치 skip: expected={}, actual={}", EXPECTED_TYPE, ceType);
            return;
        }

        final TrashDetectionRecordedPayload detectionPayload;
        final String eventId;
        try {
            final JsonNode root = this.objectMapper.readTree(payload);
            eventId = root.path("id").asText(UUID.randomUUID().toString());
            final JsonNode data = root.path("data");
            if (data.isMissingNode() || data.isNull()) {
                log.warn("trash detection SSE — data 필드 없음 skip: payload={}", payload);
                return;
            }
            detectionPayload = this.objectMapper.treeToValue(data, TrashDetectionRecordedPayload.class);
        } catch (final Exception e) {
            log.error("trash detection SSE — payload 파싱 실패 skip: payload={}", payload, e);
            return;
        }

        if (detectionPayload.raidId() == null) {
            log.debug("trash detection SSE — raidId null skip: detectionId={}", detectionPayload.detectionId());
            return;
        }

        final TrashDetectionStreamPayload streamPayload = new TrashDetectionStreamPayload(
                detectionPayload.raidId(),
                detectionPayload.detectionId(),
                detectionPayload.classId(),
                detectionPayload.className(),
                detectionPayload.confidence(),
                detectionPayload.detectionStatus(),
                detectionPayload.observedAt(),
                detectionPayload.receivedAt(),
                detectionPayload.imageUrl()
        );

        this.broadcast(detectionPayload.raidId(), eventId, streamPayload);
    }

    private void broadcast(
            final UUID raidId,
            final String eventId,
            final TrashDetectionStreamPayload streamPayload
    ) {
        final Map<UUID, SseConnection> connections = this.emitterRegistry.getByRaidId(raidId);
        if (connections.isEmpty()) {
            return;
        }

        for (final SseConnection connection : connections.values()) {
            try {
                connection.send(SseEmitter.event()
                        .id(eventId)
                        .name(EVENT_NAME)
                        .data(streamPayload));
                this.sseMetrics.incrementEventsSent();
            } catch (final IOException | IllegalStateException e) {
                log.debug("SSE send 실패 — 제거: raidId={} connectionId={} eventId={} msg={}",
                        raidId, connection.getConnectionId(), eventId, e.getMessage());
                this.emitterRegistry.deregister(raidId, connection.getConnectionId());
                try {
                    connection.getEmitter().complete();
                } catch (final Exception ignored) {
                    log.trace("SSE emitter complete 무시: raidId={} connectionId={}",
                            raidId, connection.getConnectionId());
                }
            }
        }
    }
}
