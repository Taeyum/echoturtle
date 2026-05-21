package kr.echoturtle.engagement.infrastructure.kafka;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import kr.echoturtle.common.event.TurtleTopics;
import kr.echoturtle.engagement.domain.TrashType;
import kr.echoturtle.engagement.infrastructure.persistence.RaidTrashSummaryProjectionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * robot-collection-service 수거 기록 이벤트 Consumer.
 *
 * <p>{@code turtle.collection.recorded.v1} 토픽을 구독하여 raid 별 trash_type 집계를
 * UPSERT 방식으로 갱신한다. raidId 가 null 인 수거 기록(레이드 외 수거)은 처리하지 않는다.</p>
 *
 * <p><b>Header 검증</b>: {@code ce_source} 가 {@link #EXPECTED_SOURCE} 와 일치하고
 * {@code ce_type} 이 {@link #EXPECTED_TYPE} 과 일치하는 이벤트만 처리한다.
 * 두 header 모두 {@code required = false} 로 받아 binding exception 으로 listener 가 죽지 않도록 한다.
 * 일치하지 않거나 누락된 경우 warn 로그 후 ack 처리하여 동일 메시지가 무한 재처리되지 않도록 한다
 * (Rule 6: KAFKA_CONSUMER_MUST_VERIFY_CE_SOURCE).</p>
 *
 * <p><b>Offset commit</b>: {@code ContainerProperties.AckMode.MANUAL_IMMEDIATE} 환경에서
 * {@link Acknowledgment#acknowledge()} 를 명시적으로 호출해야 offset 이 commit 된다.
 * DB 반영은 {@link RaidTrashSummaryProjectionService} 의 트랜잭션 경계를 통해 먼저 commit 하고,
 * listener 는 서비스 호출이 정상 반환된 뒤 ack 한다. 정상 처리 / 영구 skip(헤더 mismatch, payload 형식 오류,
 * 알 수 없는 enum 등) 모두 ack 하며, DB 예외처럼 재시도 가치가 있는 경우만 ack 없이 throw 한다.</p>
 *
 * <p><b>멱등성</b>: 멱등성 처리(processed_events 테이블)는 본 작업 범위 외이다.
 * UPSERT 자체가 count + delta 이므로 중복 수신 시 count 가 추가 증가하므로
 * at-least-once delivery 환경에서는 별도 dedup 키 도입이 필요하다.</p>
 *
 * @since 2026-05-13
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RobotCollectionDetectedConsumer {

    /** 허용하는 ce_source — robot-collection-service. */
    private static final String EXPECTED_SOURCE = "/turtle/robot-collection-service";

    /** 허용하는 ce_type — collection.recorded.v1. */
    private static final String EXPECTED_TYPE = "turtle.collection.recorded.v1";

    private final ObjectMapper objectMapper;
    private final RaidTrashSummaryProjectionService raidTrashSummaryProjectionService;

    /**
     * 수거 기록 이벤트 Kafka listener entry-point.
     *
     * <p>실제 처리 로직은 {@link #process(String, String, String)} 가 담당한다.
     * 본 메서드는 listener 어노테이션 + offset commit 책임만 진다.</p>
     *
     * <p>처리 결과:
     * <ul>
     *   <li>정상 처리 또는 영구 skip → {@code ack.acknowledge()} 호출 → offset commit</li>
     *   <li>retryable 예외 (DB 장애 등) → ack 없이 throw → Kafka container 재처리</li>
     * </ul>
     * </p>
     *
     * @param payload  Kafka 메시지 페이로드 (CloudEvents envelope JSON)
     * @param ceSource CloudEvents ce_source 헤더. null 허용
     * @param ceType   CloudEvents ce_type 헤더. null 허용
     * @param ack      offset commit acknowledgment
     * @since 2026-05-13
     */
    @KafkaListener(
            topics = TurtleTopics.COLLECTION_RECORDED_V1,
            groupId = "engagement-service",
            autoStartup = "${echoturtle.event.kafka.consumer.enabled:false}"
    )
    public void onCollectionRecorded(
            @Payload final String payload,
            @Header(value = "ce_source", required = false) final String ceSource,
            @Header(value = "ce_type", required = false) final String ceType,
            final Acknowledgment ack
    ) {
        try {
            this.process(payload, ceSource, ceType);
            ack.acknowledge();
        } catch (final RuntimeException e) {
            // 재시도 가치가 있는 예외 (DB 장애 등) — ack 하지 않고 throw 하여 Kafka container 가 재처리한다
            throw e;
        }
    }

    /**
     * 이벤트 본 처리 로직 — ack 책임 외부 위임.
     *
     * <p>영구 skip 사유 (헤더 누락 / mismatch / payload 형식 오류 / 알 수 없는 enum / non-positive count)
     * 는 void 로 반환하여 호출자가 ack 한다. DB 예외처럼 재시도 가치가 있는 경우만 throw 한다.</p>
     *
     * <p>본 메서드는 transaction 을 직접 열지 않는다. header/payload 검증은 transaction 밖에서 수행하고,
     * DB UPSERT 가 필요한 경우에만 {@link RaidTrashSummaryProjectionService#apply(UUID, TrashType, int)}
     * 를 호출하여 proxy 기반 transaction 을 사용한다.</p>
     *
     * @param payload  CloudEvents envelope JSON 문자열
     * @param ceSource CloudEvents ce_source 헤더 값. null 허용
     * @param ceType   CloudEvents ce_type 헤더 값. null 허용
     * @since 2026-05-13
     */
    public void process(final String payload, final String ceSource, final String ceType) {
        if (ceSource == null) {
            log.warn("collection.recorded ce_source 헤더 없음 — skip");
            return;
        }
        if (!EXPECTED_SOURCE.equals(ceSource)) {
            log.warn("collection.recorded event_source_mismatch — skip: expected={}, actual={}",
                    EXPECTED_SOURCE, ceSource);
            return;
        }
        if (ceType == null) {
            log.warn("collection.recorded ce_type 헤더 없음 — skip");
            return;
        }
        if (!EXPECTED_TYPE.equals(ceType)) {
            log.warn("collection.recorded event_type_mismatch — skip: expected={}, actual={}",
                    EXPECTED_TYPE, ceType);
            return;
        }

        final JsonNode root;
        try {
            root = this.objectMapper.readTree(payload);
        } catch (final Exception e) {
            // payload 자체가 깨진 메시지 — 재시도해도 회복 불가, skip 처리
            log.error("collection.recorded 페이로드 파싱 실패 — skip: payload={}", payload, e);
            return;
        }

        // data 필드 추출 (CloudEventEnvelope.data — JSON 오브젝트)
        final JsonNode data = root.path("data");
        if (data.isMissingNode() || data.isNull()) {
            log.warn("collection.recorded 이벤트 data 필드 없음 — skip: payload={}", payload);
            return;
        }

        // raidId 추출 — null 이면 레이드 외 수거이므로 skip
        final JsonNode raidIdNode = data.path("raidId");
        if (raidIdNode.isNull() || raidIdNode.isMissingNode()) {
            log.debug("collection.recorded raidId null — 레이드 외 수거, skip");
            return;
        }

        final UUID raidId;
        try {
            raidId = UUID.fromString(raidIdNode.asText());
        } catch (final IllegalArgumentException e) {
            log.warn("collection.recorded raidId 형식 오류 — skip: raidId={}", raidIdNode.asText());
            return;
        }

        // trashType 추출 및 TrashType enum 변환
        final String trashTypeRaw = data.path("trashType").asText(null);
        if (trashTypeRaw == null) {
            log.warn("collection.recorded trashType 필드 없음 — skip: raidId={}", raidId);
            return;
        }

        final TrashType trashType;
        try {
            trashType = TrashType.valueOf(trashTypeRaw);
        } catch (final IllegalArgumentException e) {
            log.warn("collection.recorded 알 수 없는 trashType — skip: trashType={}, raidId={}",
                    trashTypeRaw, raidId);
            return;
        }

        final int delta = data.path("count").asInt(0);
        if (delta <= 0) {
            log.warn("collection.recorded count 가 0 이하 — skip: count={}, raidId={}, trashType={}",
                    delta, raidId, trashType);
            return;
        }

        try {
            this.raidTrashSummaryProjectionService.apply(raidId, trashType, delta);
            log.debug("raid_trash_summary UPSERT 완료: raidId={}, trashType={}, delta={}", raidId, trashType, delta);
        } catch (final RuntimeException e) {
            this.raidTrashSummaryProjectionService.recordFailure(raidId, trashType, delta, e);
            throw e;
        }
    }
}
