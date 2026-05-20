package kr.echoturtle.engagement.infrastructure.kafka;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import kr.echoturtle.common.event.TurtleEventTypes;
import kr.echoturtle.common.event.TurtleTopics;
import kr.echoturtle.engagement.infrastructure.persistence.GuestOwnershipMigrationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * {@code turtle.user.guest.claimed.v1} 토픽 Kafka Consumer (engagement-service).
 *
 * <p>user-service 가 게스트 자격 흡수 완료 후 발행하는 이벤트를 수신하여
 * {@link GuestOwnershipMigrationService#migrate} 에 위임한다.</p>
 *
 * <p><b>ce_source 검증</b>: ce_source 헤더가 없거나 {@link #EXPECTED_SOURCE} 와 다르면 skip 한다.
 * ArchUnit Rule 5 (NO_SELF_CONSUME), Rule 6 (KAFKA_CONSUMER_MUST_VERIFY_CE_SOURCE) 충족.</p>
 *
 * <p><b>멱등성</b>: CloudEvents 봉투 {@code id} 필드를 {@code processed_event_id} 테이블에 INSERT 하여
 * 중복 처리를 원자적으로 차단한다. 재전달 시 {@link DataIntegrityViolationException} 이 발생하고
 * silent skip 처리한다.</p>
 *
 * <p><b>consumer group</b>: {@code engagement-service-guest-claimed} 으로 별도 분리.</p>
 *
 * @since 2026-05-19
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class UserGuestClaimedConsumer {

    /** 허용되는 CloudEvents source URI (user-service 식별자). */
    static final String EXPECTED_SOURCE = "/turtle/user-service";

    private final GuestOwnershipMigrationService migrationService;
    private final ObjectMapper objectMapper;

    /**
     * 게스트 자격 흡수 이벤트를 수신하여 engagement 소유권 마이그레이션에 위임한다.
     *
     * <p>ce_source 헤더 없음 또는 mismatch 이면 silent skip 한다.
     * envelope / data 역직렬화 실패는 {@link IllegalStateException} rethrow 로 DLT 정책을 적용한다.</p>
     *
     * @param payload  CloudEvents 봉투 JSON 문자열
     * @param ceSource CloudEvents {@code ce_source} 헤더. 헤더 부재 시 null
     * @param ceType   CloudEvents {@code ce_type} 헤더. 헤더 부재 시 null
     * @since 2026-05-19
     */
    @KafkaListener(
            topics = TurtleTopics.USER_GUEST_CLAIMED_V1,
            groupId = "engagement-service-guest-claimed",
            autoStartup = "${echoturtle.event.kafka.consumer.enabled:false}"
    )
    public void onUserGuestClaimed(
            @Payload final String payload,
            @Header(value = "ce_source", required = false) final String ceSource,
            @Header(value = "ce_type", required = false) final String ceType) {

        // ─── header 부재 skip ─────────────────────────────────────────────────────
        if (ceSource == null || ceType == null) {
            log.warn("ce_source 또는 ce_type 헤더 없는 메시지 skip — topic={}", TurtleTopics.USER_GUEST_CLAIMED_V1);
            return;
        }
        // ─── foreign ce_source skip ───────────────────────────────────────────────
        if (!EXPECTED_SOURCE.equals(ceSource)) {
            log.debug("foreign ce_source skip — source={}, topic={}", ceSource, TurtleTopics.USER_GUEST_CLAIMED_V1);
            return;
        }
        // ─── unknown ce_type skip ─────────────────────────────────────────────────
        if (!TurtleEventTypes.USER_GUEST_CLAIMED_V1.equals(ceType)) {
            log.debug("알 수 없는 ce_type skip — ceType={}", ceType);
            return;
        }

        // ─── envelope 파싱 (실패 시 rethrow → DLT) ───────────────────────────────
        final JsonNode envelope = this.readEnvelope(payload, ceType);

        // CloudEvents id 필드 추출 (멱등성 키)
        final UUID eventId = this.extractEventId(envelope, ceType);

        final JsonNode data = envelope.path("data");

        // ─── data 역직렬화 (실패 시 rethrow → DLT) ───────────────────────────────
        final UserGuestClaimedEvent event = this.deserialize(data, ceType);

        // ─── 멱등성 + 소유권 마이그레이션 ────────────────────────────────────────
        try {
            this.migrationService.migrate(
                    eventId,
                    event.userId(),
                    event.guestUserId(),
                    OffsetDateTime.now()
            );
        } catch (final DataIntegrityViolationException e) {
            // processed_event_id PK 충돌 — 이미 처리된 이벤트, silent skip
            log.info("이미 처리된 이벤트 silent skip — eventId={}, userId={}, guestUserId={}",
                    eventId, event.userId(), event.guestUserId());
        }
    }

    /**
     * CloudEvents 봉투 JSON 을 파싱한다.
     *
     * <p>parse 실패는 {@link IllegalStateException} 으로 wrap 후 rethrow 하여
     * Kafka {@code DefaultErrorHandler} 의 retry/DLT 정책이 적용되도록 한다.</p>
     *
     * @param payload Kafka payload JSON 문자열
     * @param ceType  CloudEvents {@code ce_type} 헤더 (로그 식별자)
     * @return 파싱된 envelope {@link JsonNode}
     * @throws IllegalStateException parse 실패 시 (Kafka DLT 로 전달)
     * @since 2026-05-19
     */
    private JsonNode readEnvelope(final String payload, final String ceType) {
        try {
            return this.objectMapper.readTree(payload);
        } catch (final Exception e) {
            log.error("user.guest.claimed envelope parse 실패 — DLT 로 전달: ceType={}", ceType, e);
            throw new IllegalStateException("user.guest.claimed envelope parse 실패: ceType=" + ceType, e);
        }
    }

    /**
     * CloudEvents 봉투에서 {@code id} 필드를 UUID 로 추출한다.
     *
     * <p>id 필드 누락 또는 UUID 형식 오류는 {@link IllegalStateException} 으로 rethrow 한다.</p>
     *
     * @param envelope CloudEvents 봉투 {@link JsonNode}
     * @param ceType   CloudEvents {@code ce_type} 헤더 (로그 식별자)
     * @return 이벤트 UUID
     * @throws IllegalStateException id 필드 누락 또는 UUID 파싱 실패 시
     * @since 2026-05-19
     */
    private UUID extractEventId(final JsonNode envelope, final String ceType) {
        final JsonNode idNode = envelope.path("id");
        if (idNode.isMissingNode() || idNode.isNull()) {
            throw new IllegalStateException("user.guest.claimed 이벤트 id 필드 없음: ceType=" + ceType);
        }
        try {
            return UUID.fromString(idNode.asText());
        } catch (final IllegalArgumentException e) {
            throw new IllegalStateException(
                    "user.guest.claimed 이벤트 id UUID 파싱 실패: id=" + idNode.asText(), e);
        }
    }

    /**
     * CloudEvents data 필드를 {@link UserGuestClaimedEvent} 로 역직렬화한다.
     *
     * <p>역직렬화 실패는 {@link IllegalStateException} 으로 wrap 후 rethrow 하여
     * Kafka {@code DefaultErrorHandler} 의 retry/DLT 정책이 적용되도록 한다.</p>
     *
     * @param data   CloudEvents data 필드
     * @param ceType CloudEvents {@code ce_type} 헤더 (로그 식별자)
     * @return 역직렬화된 이벤트 record
     * @throws IllegalStateException 역직렬화 실패 시 (Kafka DLT 로 전달)
     * @since 2026-05-19
     */
    private UserGuestClaimedEvent deserialize(final JsonNode data, final String ceType) {
        try {
            return this.objectMapper.treeToValue(data, UserGuestClaimedEvent.class);
        } catch (final Exception e) {
            log.error("user.guest.claimed data 역직렬화 실패 — DLT 로 전달: ceType={}", ceType, e);
            throw new IllegalStateException("user.guest.claimed data deserialize 실패: ceType=" + ceType, e);
        }
    }
}
