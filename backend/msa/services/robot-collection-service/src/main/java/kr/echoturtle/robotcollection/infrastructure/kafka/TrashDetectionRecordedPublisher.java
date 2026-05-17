package kr.echoturtle.robotcollection.infrastructure.kafka;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import kr.echoturtle.common.event.CloudEventEnvelope;
import kr.echoturtle.common.event.TurtleEventTypes;
import kr.echoturtle.common.event.TurtleTopics;
import kr.echoturtle.common.event.payload.TrashDetectionRecordedPayload;
import kr.echoturtle.robotcollection.infrastructure.persistence.TrashDetectionEntity;
import kr.echoturtle.robotcollection.infrastructure.persistence.enums.DetectionStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.header.internals.RecordHeader;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * TrashDetection 저장 완료 후 {@code turtle.trash.detection.recorded.v1} 토픽에 이벤트를 발행하는 publisher.
 *
 * <p>트랜잭션 afterCommit 시점에 호출되며, 다음 skip 정책을 적용한다.</p>
 *
 * <ul>
 *   <li>{@code payload == null} (UNIQUE 충돌로 insert skip 된 경우) → skip</li>
 *   <li>{@code payload.raidId() == null} (fail-closed — robot-device 조회 실패) → skip</li>
 *   <li>{@code payload.detectionStatus()} 가 {@code LOST} → skip (누적 집계 대상 아님)</li>
 * </ul>
 *
 * <p>send 실패 시 WARN 로그를 남기고 예외를 삼킨다 — afterCommit 단계에서 예외를 rethrow 하면
 * 이미 커밋된 트랜잭션에 영향이 없으나, Kafka 재시도 정책을 방해할 수 있으므로 로그만 기록한다.</p>
 *
 * <p>CloudEvents 헤더: {@code ce_source} / {@code ce_type} / {@code ce_id} 를 Kafka 레코드 헤더로 첨부한다.</p>
 *
 * @since 2026-05-17
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TrashDetectionRecordedPublisher {

    /** CloudEvents source URI — robot-collection-service 식별자. */
    public static final String CE_SOURCE = "/turtle/robot-collection-service";

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    /**
     * TrashDetection 감지 기록 이벤트를 {@code turtle.trash.detection.recorded.v1} 토픽에 발행한다.
     *
     * <p>skip 정책: entity null / raidId null / detectionStatus=LOST 중 하나라도 해당하면 발행하지 않는다.</p>
     *
     * @param entity 저장된 {@link TrashDetectionEntity}. UNIQUE 충돌 skip 시 null 가능
     * @since 2026-05-17
     */
    public void publish(final TrashDetectionEntity entity) {
        if (entity == null) {
            log.debug("TrashDetectionRecordedPublisher skip — entity null (UNIQUE 충돌 skip 케이스)");
            return;
        }
        if (entity.getRaidId() == null) {
            log.debug("TrashDetectionRecordedPublisher skip — raidId null (fail-closed): detectionId={}",
                    entity.getId());
            return;
        }
        if (DetectionStatus.LOST == entity.getDetectionStatus()) {
            log.debug("TrashDetectionRecordedPublisher skip — detectionStatus=LOST: detectionId={}",
                    entity.getId());
            return;
        }

        final TrashDetectionRecordedPayload payload = this.buildPayload(entity);
        final String eventId = UUID.randomUUID().toString();
        final CloudEventEnvelope envelope = CloudEventEnvelope.of(
                eventId,
                CE_SOURCE,
                TurtleEventTypes.TRASH_DETECTION_RECORDED_V1,
                OffsetDateTime.now(),
                payload
        );

        try {
            final String json = this.objectMapper.writeValueAsString(envelope);
            final ProducerRecord<String, String> record = new ProducerRecord<>(
                    TurtleTopics.TRASH_DETECTION_RECORDED_V1,
                    entity.getId().toString(),
                    json
            );
            record.headers().add(new RecordHeader("ce_source",
                    CE_SOURCE.getBytes(StandardCharsets.UTF_8)));
            record.headers().add(new RecordHeader("ce_type",
                    TurtleEventTypes.TRASH_DETECTION_RECORDED_V1.getBytes(StandardCharsets.UTF_8)));
            record.headers().add(new RecordHeader("ce_id",
                    eventId.getBytes(StandardCharsets.UTF_8)));

            this.kafkaTemplate.send(record).whenComplete((result, ex) -> {
                if (ex != null) {
                    log.warn("trash detection recorded 발행 실패 — detectionId={}, reason={}",
                            entity.getId(), ex.getMessage());
                } else {
                    log.debug("trash detection recorded 발행 성공 — detectionId={}, topic={}, partition={}, offset={}",
                            entity.getId(), TurtleTopics.TRASH_DETECTION_RECORDED_V1,
                            result.getRecordMetadata().partition(),
                            result.getRecordMetadata().offset());
                }
            });
        } catch (final JsonProcessingException e) {
            log.warn("trash detection recorded payload 직렬화 실패 — detectionId={}, reason={}",
                    entity.getId(), e.getMessage());
        }
    }

    private TrashDetectionRecordedPayload buildPayload(final TrashDetectionEntity entity) {
        final TrashDetectionEntity.Position pos = entity.getPosition();
        final TrashDetectionEntity.Size size = entity.getSize();

        final TrashDetectionRecordedPayload.Position payloadPos =
                new TrashDetectionRecordedPayload.Position(pos.x(), pos.y(), pos.z());

        final TrashDetectionRecordedPayload.Size payloadSize = (size != null)
                ? new TrashDetectionRecordedPayload.Size(size.dx(), size.dy(), size.dz())
                : null;

        return new TrashDetectionRecordedPayload(
                entity.getId(),
                entity.getTrashId(),
                entity.getDeviceId(),
                entity.getRaidId(),
                entity.getClassId(),
                entity.getClassName(),
                entity.getDetectionStatus().name(),
                entity.getObservedAt(),
                entity.getReceivedAt(),
                payloadPos,
                entity.getPositionFrameId(),
                payloadSize,
                (size != null) ? size.dx() : null,
                (size != null) ? size.dy() : null,
                (size != null) ? size.dz() : null,
                entity.getConfidence(),
                entity.getImageUrl()
        );
    }
}
