package kr.echoturtle.robotcollection.infrastructure.kafka;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import kr.echoturtle.common.event.TurtleTopics;
import kr.echoturtle.robotcollection.application.RaidViewProjectionService;
import kr.echoturtle.robotcollection.application.event.RaidActivatedEvent;
import kr.echoturtle.robotcollection.application.event.RaidCancelledEvent;
import kr.echoturtle.robotcollection.application.event.RaidCompletedEvent;
import kr.echoturtle.robotcollection.application.event.RaidCreatedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

/**
 * raid lifecycle Kafka Consumer — engagement-service 의 raid lifecycle 이벤트를 소비하여
 * {@code robot_collection.raid_view} 를 갱신한다.
 *
 * <p>수신 토픽: {@code turtle.raid.lifecycle.v1} ({@link TurtleTopics#RAID_LIFECYCLE_V1})</p>
 *
 * <p><b>ce_source 검증</b>: ce_source 헤더가 없거나 {@link #EXPECTED_SOURCE} 와 다르면 skip 한다.
 * ArchUnit Rule 5 (NO_SELF_CONSUME), Rule 6 (KAFKA_CONSUMER_MUST_VERIFY_CE_SOURCE) 를 충족한다.</p>
 *
 * <p><b>ce_type 분기</b>: {@code data} 필드를 각 lifecycle event record 로 역직렬화하여
 * {@link RaidViewProjectionService} 에 위임한다.</p>
 *
 * <p><b>consumer group</b>: {@code robot-collection-service-raid-view} 로 별도 분리.
 * 기존 {@code robot-collection-service} group 과 독립 rebalance / offset 관리.</p>
 *
 * @since 2026-05-16
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RaidViewConsumer {

    private static final String EXPECTED_SOURCE = "/turtle/engagement-service";

    private static final String CE_TYPE_RAID_CREATED   = "turtle.raid.created.v1";
    private static final String CE_TYPE_RAID_ACTIVATED = "turtle.raid.activated.v1";
    private static final String CE_TYPE_RAID_COMPLETED = "turtle.raid.completed.v1";
    private static final String CE_TYPE_RAID_CANCELLED = "turtle.raid.cancelled.v1";

    private final RaidViewProjectionService projectionService;
    private final ObjectMapper objectMapper;

    /**
     * raid lifecycle 이벤트를 수신하여 raid_view 를 갱신한다.
     *
     * <p>ce_source 헤더 없음 또는 mismatch 이면 skip 한다.
     * ce_type 이 4 종 중 하나가 아니면 debug 로그 후 skip 한다.</p>
     *
     * @param payload   CloudEvents 봉투 JSON 문자열
     * @param ceSource  CloudEvents {@code ce_source} 헤더. 헤더 부재 시 null
     * @param ceType    CloudEvents {@code ce_type} 헤더. 헤더 부재 시 null
     * @since 2026-05-16
     */
    @KafkaListener(
            topics = TurtleTopics.RAID_LIFECYCLE_V1,
            groupId = "robot-collection-service-raid-view"
    )
    public void onRaidLifecycle(
            @Payload final String payload,
            @Header(name = "ce_source", required = false) final String ceSource,
            @Header(name = "ce_type", required = false) final String ceType) {

        if (ceSource == null || ceType == null) {
            log.warn("ce_source 또는 ce_type 헤더 없는 메시지 skip — topic={}", TurtleTopics.RAID_LIFECYCLE_V1);
            return;
        }
        if (!EXPECTED_SOURCE.equals(ceSource)) {
            log.debug("foreign ce_source skip — source={}, topic={}", ceSource, TurtleTopics.RAID_LIFECYCLE_V1);
            return;
        }

        final JsonNode envelope = this.readEnvelope(payload, ceType);
        final JsonNode data = envelope.path("data");

        switch (ceType) {
            case CE_TYPE_RAID_CREATED ->
                    this.projectionService.applyCreated(this.deserialize(data, RaidCreatedEvent.class, ceType));
            case CE_TYPE_RAID_ACTIVATED ->
                    this.projectionService.applyActivated(this.deserialize(data, RaidActivatedEvent.class, ceType));
            case CE_TYPE_RAID_COMPLETED ->
                    this.projectionService.applyCompleted(this.deserialize(data, RaidCompletedEvent.class, ceType));
            case CE_TYPE_RAID_CANCELLED ->
                    this.projectionService.applyCancelled(this.deserialize(data, RaidCancelledEvent.class, ceType));
            default -> log.debug("알 수 없는 ce_type skip — ceType={}", ceType);
        }
    }

    /**
     * CloudEvents 봉투 JSON 을 파싱한다.
     *
     * <p>parse 실패는 {@link IllegalStateException} 으로 wrap 후 rethrow 하여
     * Kafka {@code DefaultErrorHandler} 의 retry/DLT 정책이 적용되도록 한다.
     * silent skip 금지.</p>
     *
     * @param payload Kafka payload JSON 문자열
     * @param ceType  CloudEvents {@code ce_type} 헤더 (로그 식별자)
     * @return 파싱된 envelope {@link JsonNode}
     * @throws IllegalStateException parse 실패 시 (Kafka DLT 로 전달)
     */
    private JsonNode readEnvelope(final String payload, final String ceType) {
        try {
            return this.objectMapper.readTree(payload);
        } catch (final Exception e) {
            log.error("raid lifecycle envelope JSON parse 실패 — DLT 로 전달: ceType={}", ceType, e);
            throw new IllegalStateException("raid lifecycle envelope parse 실패: ceType=" + ceType, e);
        }
    }

    /**
     * data 필드를 lifecycle event record 로 역직렬화한다.
     *
     * <p>역직렬화 실패는 {@link IllegalStateException} 으로 wrap 후 rethrow 하여
     * Kafka {@code DefaultErrorHandler} 의 retry/DLT 정책이 적용되도록 한다.
     * silent skip 금지.</p>
     *
     * @param data    CloudEvents data 필드
     * @param type    역직렬화 대상 event record 클래스
     * @param ceType  CloudEvents {@code ce_type} 헤더 (로그 식별자)
     * @param <T>     event record 타입
     * @return 역직렬화된 event record
     * @throws IllegalStateException 역직렬화 실패 시 (Kafka DLT 로 전달)
     */
    private <T> T deserialize(final JsonNode data, final Class<T> type, final String ceType) {
        try {
            return this.objectMapper.treeToValue(data, type);
        } catch (final Exception e) {
            log.error("raid lifecycle data 역직렬화 실패 — DLT 로 전달: ceType={}, type={}",
                    ceType, type.getSimpleName(), e);
            throw new IllegalStateException(
                    "raid lifecycle data deserialize 실패: ceType=" + ceType + ", type=" + type.getSimpleName(), e);
        }
    }
}
