package kr.echoturtle.chatmedia.infrastructure.kafka;

import kr.echoturtle.chatmedia.infrastructure.persistence.ProcessedEventEntity;
import kr.echoturtle.chatmedia.infrastructure.persistence.ProcessedEventRepository;
import kr.echoturtle.common.event.TurtleTopics;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;

/**
 * chat-media-service Kafka 이벤트 Consumer.
 *
 * <p>외부 서비스에서 발행된 이벤트를 소비하여 chat-media 도메인에 필요한 처리를 수행한다.
 * ce_source 헤더 검증으로 자기 자신이 발행한 이벤트는 skip 한다 (Rule 5: NO_SELF_CONSUME).
 * processed_events 테이블 기반 멱등성으로 중복 처리를 방지한다 (Rule 6: KAFKA_CONSUMER_MUST_VERIFY_CE_SOURCE).</p>
 *
 * <p>소비 토픽:
 * <ul>
 *   <li>{@code turtle.participation.verified.v1} — 레이드 참여 인증 이벤트 (RAID_ONLY 사진 접근 권한)</li>
 * </ul>
 * </p>
 *
 * @since 2026-05-12
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(
        prefix = "echoturtle.event.kafka.consumer",
        name = "enabled",
        havingValue = "true"
)
public class ChatMediaEventConsumer {

    /** chat-media-service 자신의 CloudEvents source. */
    private static final String SELF_SOURCE = "/turtle/chat-media-service";

    /** 허용하는 외부 서비스 ce_source 목록. */
    private static final Set<String> ALLOWED_SOURCES = Set.of(
            "/turtle/engagement-service",
            "/turtle/robot-device-service",
            "/turtle/user-core-service"
    );

    private final ProcessedEventRepository processedEventRepository;

    /**
     * 레이드 참여 인증 이벤트를 소비한다.
     *
     * <p>ce_source 가 자기 자신({@code /turtle/chat-media-service}) 이면 skip 한다.
     * ce_source 가 허용 목록에 없으면 event_source_mismatch 로 거부한다.
     * CloudEvent id 기반 멱등성으로 이미 처리한 이벤트는 중복 처리하지 않는다.</p>
     *
     * @param payload  Kafka 메시지 페이로드
     * @param ceSource CloudEvents ce_source 헤더 (발원지 URI)
     * @param ceId     CloudEvents ce_id 헤더 (이벤트 고유 식별자, required=false — null 시 skip)
     * @since 2026-05-12
     */
    @KafkaListener(
            topics = TurtleTopics.PARTICIPATION_VERIFIED_V1,
            groupId = "chat-media-service"
    )
    @Transactional
    public void onParticipationVerified(
            @Payload final String payload,
            @Header("ce_source") final String ceSource,
            @Header(value = "ce_id", required = false) final String ceId
    ) {
        // Rule 5: NO_SELF_CONSUME — 자기 자신이 발행한 이벤트 skip
        if (SELF_SOURCE.equals(ceSource)) {
            log.debug("ce_source 자기 자신 — skip. topic=participation_verified, ceSource={}", ceSource);
            return;
        }

        // Rule 6: KAFKA_CONSUMER_MUST_VERIFY_CE_SOURCE — 허용된 source 만 처리
        if (!ALLOWED_SOURCES.contains(ceSource)) {
            log.error("event_source_mismatch: 허용되지 않은 ce_source. ceSource={}, 허용={}", ceSource, ALLOWED_SOURCES);
            return;
        }

        // ce_id 헤더 누락 메시지 — 멱등성 보장 불가로 skip
        if (ceId == null) {
            log.warn("ce_id 헤더 없는 메시지 — skip: topic={}", TurtleTopics.PARTICIPATION_VERIFIED_V1);
            return;
        }

        // 멱등성 처리: 이미 처리한 이벤트 skip
        if (this.processedEventRepository.existsById(ceId)) {
            log.debug("이미 처리된 이벤트 — skip: ceId={}", ceId);
            return;
        }

        // concurrent consumer 에 의한 동시 INSERT 시 DataIntegrityViolationException 방어
        try {
            this.processedEventRepository.save(
                    ProcessedEventEntity.create(ceId, TurtleTopics.PARTICIPATION_VERIFIED_V1));
        } catch (final DataIntegrityViolationException e) {
            log.debug("이미 처리된 이벤트 (concurrent insert) — skip: ceId={}", ceId);
            return;
        }

        log.debug("participation.verified 이벤트 처리 — ceSource={}, ceId={}", ceSource, ceId);

        // Phase 1: 실제 RAID_ONLY 권한 캐싱 등 비즈니스 처리는 Phase 2 에서 추가
        // 현재는 이벤트 수신 확인 + 멱등성 처리만 수행
    }
}
