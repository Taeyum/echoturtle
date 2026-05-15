package kr.echoturtle.notification.infrastructure.kafka;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import kr.echoturtle.common.event.TurtleEventTypes;
import kr.echoturtle.notification.application.port.NotificationProducerPort;
import kr.echoturtle.notification.domain.NotificationType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

/**
 * 다른 도메인의 Kafka 이벤트를 소비하여 알림을 생성하는 컴포넌트.
 *
 * <p>소비 대상 토픽:
 * <ul>
 *   <li>{@code turtle.raid.lifecycle.v1} — turtle.raid.completed.v1, turtle.raid.cancelled.v1</li>
 *   <li>{@code turtle.photo.uploaded.v1} — turtle.photo.confirmed.v1</li>
 * </ul>
 * </p>
 *
 * <p>ArchUnit Rule 5 (NO_SELF_CONSUME) 준수: user-service가 발행하는 {@code turtle.user-lifecycle.v1}은 소비하지 않는다.
 * ArchUnit Rule 6 (KAFKA_CONSUMER_MUST_VERIFY_CE_SOURCE) 준수: ce_source 헤더를 검증한다.</p>
 *
 * <p>fan-out idempotency: 두 listener 모두 envelope JSON 의 {@code id} 필드를 추출하여
 * {@link NotificationProducerPort#produce} 의 첫 인자로 전달한다. service 는 동일
 * {@code (envelope_id, recipient_id, notification_type)} dedup key 에 대해 사전
 * {@code existsBy} check 로 silent skip 한다. race window 의 unique constraint 위반은
 * service 가 그대로 propagate 하며 Kafka 재배달이 다음 시도에 동일 사전 check 로 흡수한다.
 * deserialization 단계 IOException 은 메시지 형식 오류이므로 retry 무의미 — log + ack 후 종료한다.</p>
 *
 * <p>offset commit: container factory 가 {@code AckMode.MANUAL_IMMEDIATE} 로 설정되어 있어
 * listener 에서 명시적으로 {@link Acknowledgment#acknowledge()} 를 호출해야 한다.
 * 정상 처리·skip·deserialization 실패는 ack 호출 후 종료한다. produce 단계의 dedup race
 * propagation 등 예외는 ack 호출 없이 propagate 되어 {@code DefaultErrorHandler} 의 retry/DLT 가
 * 동작한다.</p>
 *
 * @since 2026-05-10
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationEventConsumer {

    private static final String EXPECTED_RAID_SOURCE = "/turtle/engagement-service";
    private static final String EXPECTED_PHOTO_SOURCE = "/turtle/chat-media-service";

    private final NotificationProducerPort notificationProducerPort;
    private final ObjectMapper objectMapper;
    private final MeterRegistry meterRegistry;

    /**
     * 레이드 생애주기 이벤트를 소비하여 알림을 생성한다.
     *
     * <p>ce_source를 검증하여 이벤트 위조를 방지한다.
     * ce_source 헤더가 없으면 {@code ce_source_missing_total} 메트릭을 증가시키고 메시지를 건너뛴다.
     * 검증 실패 시 {@code event_source_mismatch_total} 메트릭을 증가시키고 메시지를 건너뛴다.</p>
     *
     * @param payload   이벤트 페이로드 (JSON)
     * @param ceSource  CloudEvents ce_source 헤더 (없으면 null)
     * @param ceType    CloudEvents ce_type 헤더
     * @param ack       offset commit 용 Acknowledgment (MANUAL_IMMEDIATE)
     */
    @KafkaListener(
        topics = "#{T(kr.echoturtle.common.event.TurtleTopics).RAID_LIFECYCLE_V1}",
        groupId = "user-service-notification",
        containerFactory = "kafkaListenerContainerFactory"
    )
    public void consumeRaidLifecycle(
            @Payload String payload,
            @Header(value = "ce_source", required = false) String ceSource,
            @Header(value = "ce_type", required = false) String ceType,
            Acknowledgment ack) {

        if (ceSource == null || ceSource.isBlank()) {
            incrementMissingSourceMetric("raid-lifecycle");
            log.warn("ce_source 헤더 누락: topic=raid-lifecycle");
            ack.acknowledge();
            return;
        }

        if (!EXPECTED_RAID_SOURCE.equals(ceSource)) {
            incrementSourceMismatchMetric(ceSource, "raid-lifecycle");
            log.error("ce_source 검증 실패: expected={}, actual={}", EXPECTED_RAID_SOURCE, ceSource);
            ack.acknowledge();
            return;
        }

        if (ceType == null) {
            log.warn("ce_type 헤더 누락: topic=raid-lifecycle");
            ack.acknowledge();
            return;
        }

        // deserialization 단계(readTree / treeToValue)에서 발생한 IOException 은
        // 메시지 형식 오류이므로 retry 해도 의미 없다 — log + ack + return 으로 처리한다.
        // fan-out produce 단계의 예외는 Kafka 재배달이 동작하도록 catch 하지 않는다.
        final JsonNode root;
        final UUID envelopeId;
        try {
            // engagement-service 의 OutboxPublisher 가 CloudEventEnvelope 전체를 JSON 으로 직렬화해
            // Kafka value 로 발행하므로 (PollingOutboxRelay#publishSingle 참고),
            // 실제 페이로드는 envelope wrapper 이고 도메인 데이터는 `data` 필드에 들어있다.
            root = this.objectMapper.readTree(payload);
        } catch (IOException e) {
            log.error("레이드 이벤트 JSON 파싱 실패 (메시지 형식 오류 — retry 불필요): ceType={}, error={}",
                ceType, e.getMessage(), e);
            ack.acknowledge();
            return;
        }

        // envelope.id 누락 시 보안 가드 + skip (보안: 위조 메시지 방어, 형식 위반)
        final JsonNode idNode = root.get("id");
        if (idNode == null || idNode.isNull() || idNode.asText().isBlank()) {
            log.warn("envelope id 필드 누락 — skip: ceType={}", ceType);
            ack.acknowledge();
            return;
        }
        try {
            envelopeId = UUID.fromString(idNode.asText());
        } catch (IllegalArgumentException e) {
            log.warn("envelope id UUID 형식 오류 — skip: ceType={}, id={}", ceType, idNode.asText());
            ack.acknowledge();
            return;
        }

        final JsonNode dataNode = root.get("data");
        if (dataNode == null || dataNode.isNull()) {
            log.warn("레이드 이벤트 data 필드 누락: ceType={}", ceType);
            ack.acknowledge();
            return;
        }

        final NotificationType type;
        final UUID raidId;
        final List<UUID> recipients;
        try {
            // ce_type 별로 data 를 각 도메인 payload record 로 매핑한 뒤 participantUserIds 에 대해 fan-out 한다.
            switch (ceType) {
                case TurtleEventTypes.RAID_COMPLETED_V1 -> {
                    final RaidCompletedPayload payloadData =
                            this.objectMapper.treeToValue(dataNode, RaidCompletedPayload.class);
                    type = NotificationType.RAID_COMPLETED;
                    raidId = payloadData.raidId();
                    recipients = payloadData.participantUserIds();
                }
                case TurtleEventTypes.RAID_CANCELLED_V1 -> {
                    final RaidCancelledPayload payloadData =
                            this.objectMapper.treeToValue(dataNode, RaidCancelledPayload.class);
                    type = NotificationType.RAID_CANCELLED;
                    raidId = payloadData.raidId();
                    recipients = payloadData.participantUserIds();
                }
                default -> {
                    log.debug("처리 대상이 아닌 레이드 이벤트 유형: ceType={}", ceType);
                    ack.acknowledge();
                    return;
                }
            }
        } catch (JsonProcessingException e) {
            log.error("레이드 이벤트 data 역직렬화 실패 (메시지 형식 오류 — retry 불필요): ceType={}, error={}",
                ceType, e.getMessage(), e);
            ack.acknowledge();
            return;
        }

        if (recipients == null || recipients.isEmpty()) {
            log.info("레이드 알림 수신 대상자 없음 — skip: raidId={}, ceType={}", raidId, ceType);
            ack.acknowledge();
            return;
        }

        final String title = switch (type) {
            case RAID_COMPLETED -> "레이드가 완료되었습니다!";
            case RAID_CANCELLED -> "레이드가 취소되었습니다.";
            default -> "레이드 알림";
        };
        final String body = switch (type) {
            case RAID_COMPLETED -> "참여하신 레이드가 완료되었습니다.";
            case RAID_CANCELLED -> "참여하신 레이드가 취소되었습니다.";
            default -> "레이드 알림";
        };
        final String actionUrl = "/raids/" + raidId;

        // fan-out: produce 단계에서 dedup race propagation 등 예외가 발생하면 ack 호출 없이 propagate 된다.
        // 이 경우 DefaultErrorHandler 가 retry → DLT 로 흘려보낸다.
        for (final UUID recipientId : recipients) {
            if (recipientId == null) {
                continue;
            }
            // 동일 dedup key 가 이미 존재하면 service 가 사전 existsBy check 로 silent skip 한다.
            this.notificationProducerPort.produce(envelopeId, recipientId, type, title, body, actionUrl);
        }
        ack.acknowledge();
    }

    /**
     * 사진 confirm 이벤트를 소비하여 업로더에게 알림을 생성한다.
     *
     * <p>chat-media-service 의 {@code ChatMediaEventPublisher#publishPhotoConfirmed} 가
     * {@code CloudEventEnvelope} 로 wrapping 하여 발행하므로 envelope.id 를 추출해
     * fan-out idempotency dedup key 로 사용한다. 수신자는 업로더({@code uploaderId}) 단일이다.</p>
     *
     * <p>ce_source 를 검증해 이벤트 위조를 방지하고, ce_type 이
     * {@link TurtleEventTypes#PHOTO_CONFIRMED_V1} 인지 검증해 동일 토픽에 들어올 수 있는
     * 다른 ce_type 이 {@code PHOTO_CONFIRMED} 알림으로 변환되지 않도록 막는다.</p>
     *
     * @param payload  이벤트 페이로드 (JSON, CloudEventEnvelope)
     * @param ceSource CloudEvents ce_source 헤더 (없으면 null)
     * @param ceType   CloudEvents ce_type 헤더
     * @param ack      offset commit 용 Acknowledgment (MANUAL_IMMEDIATE)
     */
    @KafkaListener(
        topics = "#{T(kr.echoturtle.common.event.TurtleTopics).PHOTO_UPLOADED_V1}",
        groupId = "user-service-notification",
        containerFactory = "kafkaListenerContainerFactory"
    )
    public void consumePhotoUploaded(
            @Payload String payload,
            @Header(value = "ce_source", required = false) String ceSource,
            @Header(value = "ce_type", required = false) String ceType,
            Acknowledgment ack) {

        if (ceSource == null || ceSource.isBlank()) {
            incrementMissingSourceMetric("photo-uploaded");
            log.warn("ce_source 헤더 누락: topic=photo-uploaded");
            ack.acknowledge();
            return;
        }

        if (!EXPECTED_PHOTO_SOURCE.equals(ceSource)) {
            incrementSourceMismatchMetric(ceSource, "photo-uploaded");
            log.error("ce_source 검증 실패: expected={}, actual={}", EXPECTED_PHOTO_SOURCE, ceSource);
            ack.acknowledge();
            return;
        }

        // ce_type 검증: photo 토픽은 사실상 confirmed 전용이지만 contract 상
        // 동일 토픽에 잘못 들어온/future ce_type 까지 PHOTO_CONFIRMED 알림으로 처리하지 않도록 가드한다.
        // raid path 는 switch default 로 동일 효과를 얻지만 photo path 는 type 분기가 없으므로
        // 명시적 equals 비교를 사용한다.
        if (!TurtleEventTypes.PHOTO_CONFIRMED_V1.equals(ceType)) {
            log.debug("처리 대상이 아닌 사진 이벤트 유형: ceType={}", ceType);
            ack.acknowledge();
            return;
        }

        // photo publisher 는 CloudEventEnvelope 로 wrapping 하여 발행하므로 envelope.id 를 추출한다.
        final JsonNode root;
        final UUID envelopeId;
        try {
            root = this.objectMapper.readTree(payload);
        } catch (IOException e) {
            log.error("사진 이벤트 JSON 파싱 실패 (메시지 형식 오류 — retry 불필요): ceType={}, error={}",
                ceType, e.getMessage(), e);
            ack.acknowledge();
            return;
        }

        final JsonNode idNode = root.get("id");
        if (idNode == null || idNode.isNull() || idNode.asText().isBlank()) {
            log.warn("envelope id 필드 누락 — skip: ceType={}", ceType);
            ack.acknowledge();
            return;
        }
        try {
            envelopeId = UUID.fromString(idNode.asText());
        } catch (IllegalArgumentException e) {
            log.warn("envelope id UUID 형식 오류 — skip: ceType={}, id={}", ceType, idNode.asText());
            ack.acknowledge();
            return;
        }

        final JsonNode dataNode = root.get("data");
        if (dataNode == null || dataNode.isNull()) {
            log.warn("사진 이벤트 data 필드 누락: ceType={}", ceType);
            ack.acknowledge();
            return;
        }

        final PhotoConfirmedPayload data;
        try {
            data = this.objectMapper.treeToValue(dataNode, PhotoConfirmedPayload.class);
        } catch (JsonProcessingException e) {
            log.error("사진 이벤트 data 역직렬화 실패 (메시지 형식 오류 — retry 불필요): ceType={}, error={}",
                ceType, e.getMessage(), e);
            ack.acknowledge();
            return;
        }

        if (data.uploaderId() == null) {
            log.warn("사진 이벤트 uploaderId 누락 — skip: ceType={}", ceType);
            ack.acknowledge();
            return;
        }

        final String actionUrl = data.raidId() != null
            ? "/raids/" + data.raidId() + "/photos/" + data.photoId()
            : "/photos/" + data.photoId();

        // produce 단계 dedup 외 예외는 ack 없이 propagate → DefaultErrorHandler retry/DLT.
        this.notificationProducerPort.produce(
            envelopeId,
            data.uploaderId(),
            NotificationType.PHOTO_CONFIRMED,
            "사진이 확인되었습니다!",
            "업로드하신 사진의 쓰레기 종류가 확정되었습니다.",
            actionUrl
        );
        ack.acknowledge();
    }

    private void incrementSourceMismatchMetric(String actualSource, String topic) {
        Counter.builder("event_source_mismatch_total")
            .tag("topic", topic)
            .tag("actual_source", actualSource)
            .register(this.meterRegistry)
            .increment();
    }

    private void incrementMissingSourceMetric(String topic) {
        Counter.builder("ce_source_missing_total")
            .tag("topic", topic)
            .register(this.meterRegistry)
            .increment();
    }

    /**
     * 레이드 완료 이벤트 data 페이로드 (engagement-service {@code RaidCompletedEvent} 와 정합).
     *
     * <p>알림 생성에 필요한 최소 필드만 매핑한다 — title/body 는 type 으로, actionUrl 은
     * raidId 만 사용하므로 source JSON 의 {@code raidType}, {@code completedAt} 등 나머지
     * 필드는 매핑 대상에서 제외한다. Spring 의 ObjectMapper 기본값
     * {@code FAIL_ON_UNKNOWN_PROPERTIES=false} 가 unknown property 를 안전하게 무시하므로
     * engagement 측 schema 가 확장돼도 consumer 는 영향받지 않는다.</p>
     *
     * @param raidId             완료된 레이드 ID
     * @param participantUserIds 알림 fan-out 대상 사용자 ID 목록 (APPLIED + VERIFIED 참여자)
     */
    public record RaidCompletedPayload(
            UUID raidId,
            List<UUID> participantUserIds) {}

    /**
     * 레이드 취소 이벤트 data 페이로드 (engagement-service {@code RaidCancelledEvent} 와 정합).
     *
     * <p>{@link RaidCompletedPayload} 와 동일 정책 — 알림 생성에 사용되지 않는 source JSON
     * 필드 (예: {@code cancelledAt}) 는 매핑하지 않고 ObjectMapper 의 unknown property 무시
     * 동작에 의존한다.</p>
     *
     * @param raidId             취소된 레이드 ID
     * @param participantUserIds 알림 fan-out 대상 사용자 ID 목록 (APPLIED + VERIFIED 참여자)
     */
    public record RaidCancelledPayload(
            UUID raidId,
            List<UUID> participantUserIds) {}

    /**
     * 사진 확정 이벤트 data 페이로드 (chat-media-service {@code PhotoConfirmedPayload} 와 정합).
     *
     * <p>알림 생성에 필요한 최소 필드만 매핑한다 — uploaderId 는 수신자, raidId/photoId 는
     * actionUrl 구성에 사용한다. {@code objectKey}, {@code trashType}, {@code visibility},
     * {@code confirmedAt} 등은 ObjectMapper 의 unknown property 무시 동작으로 안전하게 생략한다.</p>
     *
     * @param photoId    사진 ID (UUIDv7 문자열, chat-media-service 측 schema 와 동일)
     * @param raidId     사진이 속한 레이드 ID (nullable)
     * @param uploaderId 업로더 사용자 ID — 알림 수신자
     */
    public record PhotoConfirmedPayload(
            String photoId,
            UUID raidId,
            UUID uploaderId) {}
}
