package kr.echoturtle.chatmedia.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

/**
 * Kafka consumer 멱등성 처리 테이블 Entity.
 *
 * <p>CloudEvent id 기반으로 이미 처리한 이벤트를 추적하여 중복 처리를 방지한다.
 * 동일 eventId 에 대해 두 번째 처리 시 {@code processedEvents} 테이블에서 존재 여부를 확인하고 skip 한다.</p>
 *
 * @since 2026-05-12
 */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "processed_events", schema = "chat")
public class ProcessedEventEntity {

    /** CloudEvent id (UUIDv7 문자열). */
    @Id
    @Column(name = "event_id", nullable = false, length = 36)
    private String eventId;

    /** 원본 Kafka 토픽. */
    @Column(name = "topic", nullable = false, length = 200)
    private String topic;

    /** 처리 완료 시각. */
    @Column(name = "processed_at", nullable = false)
    private OffsetDateTime processedAt;

    /**
     * 처리된 이벤트 레코드를 생성한다.
     *
     * @param eventId CloudEvent id
     * @param topic   원본 Kafka 토픽
     * @return 생성된 {@link ProcessedEventEntity}
     */
    public static ProcessedEventEntity create(final String eventId, final String topic) {
        final ProcessedEventEntity entity = new ProcessedEventEntity();
        entity.eventId = eventId;
        entity.topic = topic;
        entity.processedAt = OffsetDateTime.now();
        return entity;
    }
}
