package kr.echoturtle.notification.infrastructure.kafka;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.List;
import java.util.UUID;
import kr.echoturtle.notification.application.port.NotificationProducerPort;
import kr.echoturtle.notification.domain.NotificationType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

/**
 * 다른 도메인의 Kafka 이벤트를 소비하여 알림을 생성하는 컴포넌트.
 *
 * <p>소비 대상 토픽:
 * <ul>
 *   <li>{@code turtle.raid.lifecycle.v1} — turtle.raid.completed.v1, turtle.raid.cancelled.v1</li>
 *   <li>{@code turtle.photo.uploaded.v1} — chat.photo.confirmed.v1</li>
 * </ul>
 * </p>
 *
 * <p>ArchUnit Rule 5 (NO_SELF_CONSUME) 준수: user-service가 발행하는 {@code turtle.user-lifecycle.v1}은 소비하지 않는다.
 * ArchUnit Rule 6 (KAFKA_CONSUMER_MUST_VERIFY_CE_SOURCE) 준수: ce_source 헤더를 검증한다.</p>
 *
 * @since 2026-05-10
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationEventConsumer {

    private static final String EXPECTED_RAID_SOURCE = "/turtle/engagement-service";
    private static final String EXPECTED_PHOTO_SOURCE = "/turtle/chat-service";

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
     */
    @KafkaListener(
        topics = "#{T(kr.echoturtle.common.event.TurtleTopics).RAID_LIFECYCLE_V1}",
        groupId = "user-service-notification",
        containerFactory = "kafkaListenerContainerFactory"
    )
    public void consumeRaidLifecycle(
            @Payload String payload,
            @Header(value = "ce_source", required = false) String ceSource,
            @Header(value = "ce_type", required = false) String ceType) {

        if (ceSource == null || ceSource.isBlank()) {
            incrementMissingSourceMetric("raid-lifecycle");
            log.warn("ce_source 헤더 누락: topic=raid-lifecycle");
            return;
        }

        if (!EXPECTED_RAID_SOURCE.equals(ceSource)) {
            incrementSourceMismatchMetric(ceSource, "raid-lifecycle");
            log.error("ce_source 검증 실패: expected={}, actual={}", EXPECTED_RAID_SOURCE, ceSource);
            return;
        }

        if (ceType == null) {
            log.warn("ce_type 헤더 누락: topic=raid-lifecycle");
            return;
        }

        try {
            // engagement-service 의 OutboxPublisher 가 CloudEventEnvelope 전체를 JSON 으로 직렬화해
            // Kafka value 로 발행하므로 (PollingOutboxRelay#publishSingle 참고),
            // 실제 페이로드는 envelope wrapper 이고 도메인 데이터는 `data` 필드에 들어있다.
            // ce_type 별로 data 를 각 도메인 payload record 로 매핑한 뒤 participantUserIds 에 대해 fan-out 한다.
            final JsonNode root = this.objectMapper.readTree(payload);
            final JsonNode dataNode = root.get("data");
            if (dataNode == null || dataNode.isNull()) {
                log.warn("레이드 이벤트 data 필드 누락: ceType={}", ceType);
                return;
            }

            final NotificationType type;
            final UUID raidId;
            final List<UUID> recipients;
            switch (ceType) {
                case "turtle.raid.completed.v1" -> {
                    final RaidCompletedPayload payloadData =
                            this.objectMapper.treeToValue(dataNode, RaidCompletedPayload.class);
                    type = NotificationType.RAID_COMPLETED;
                    raidId = payloadData.raidId();
                    recipients = payloadData.participantUserIds();
                }
                case "turtle.raid.cancelled.v1" -> {
                    final RaidCancelledPayload payloadData =
                            this.objectMapper.treeToValue(dataNode, RaidCancelledPayload.class);
                    type = NotificationType.RAID_CANCELLED;
                    raidId = payloadData.raidId();
                    recipients = payloadData.participantUserIds();
                }
                default -> {
                    log.debug("처리 대상이 아닌 레이드 이벤트 유형: ceType={}", ceType);
                    return;
                }
            }

            if (recipients == null || recipients.isEmpty()) {
                log.info("레이드 알림 수신 대상자 없음 — skip: raidId={}, ceType={}", raidId, ceType);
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

            for (final UUID recipientId : recipients) {
                if (recipientId == null) {
                    continue;
                }
                this.notificationProducerPort.produce(recipientId, type, title, body, actionUrl);
            }
        } catch (Exception e) {
            log.error("레이드 이벤트 처리 실패: ceType={}, error={}", ceType, e.getMessage(), e);
        }
    }

    /**
     * 사진 업로드 이벤트를 소비하여 알림을 생성한다.
     *
     * <p>ce_source를 검증하여 이벤트 위조를 방지한다.
     * ce_source 헤더가 없으면 {@code ce_source_missing_total} 메트릭을 증가시키고 메시지를 건너뛴다.</p>
     *
     * @param payload  이벤트 페이로드 (JSON)
     * @param ceSource CloudEvents ce_source 헤더 (없으면 null)
     */
    @KafkaListener(
        topics = "#{T(kr.echoturtle.common.event.TurtleTopics).PHOTO_UPLOADED_V1}",
        groupId = "user-service-notification",
        containerFactory = "kafkaListenerContainerFactory"
    )
    public void consumePhotoUploaded(
            @Payload String payload,
            @Header(value = "ce_source", required = false) String ceSource) {

        if (ceSource == null || ceSource.isBlank()) {
            incrementMissingSourceMetric("photo-uploaded");
            log.warn("ce_source 헤더 누락: topic=photo-uploaded");
            return;
        }

        if (!EXPECTED_PHOTO_SOURCE.equals(ceSource)) {
            incrementSourceMismatchMetric(ceSource, "photo-uploaded");
            log.error("ce_source 검증 실패: expected={}, actual={}", EXPECTED_PHOTO_SOURCE, ceSource);
            return;
        }

        try {
            PhotoEventPayload event = this.objectMapper.readValue(payload, PhotoEventPayload.class);
            this.notificationProducerPort.produce(
                event.recipientId(),
                NotificationType.PHOTO_CONFIRMED,
                "사진이 확인되었습니다!",
                event.message(),
                event.actionUrl()
            );
        } catch (Exception e) {
            log.error("사진 이벤트 처리 실패: error={}", e.getMessage(), e);
        }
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
     * 사진 이벤트 페이로드.
     *
     * @param recipientId 수신자 사용자 ID
     * @param message     알림 본문 메시지
     * @param actionUrl   클릭 시 이동할 URL (nullable)
     */
    public record PhotoEventPayload(UUID recipientId, String message, String actionUrl) {}
}
