package kr.echoturtle.robotcollection.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Kafka consumer 멱등성 보장용 처리 완료 이벤트 ID 엔티티 (robot-collection 스키마).
 *
 * <p>{@code robot_collection.processed_event_id} 테이블에 매핑된다.
 * CloudEvents 봉투 {@code id} 필드를 PK 로 삽입하여 중복 처리를 구조적으로 차단한다.</p>
 *
 * @since 2026-05-19
 */
@Entity
@Table(name = "processed_event_id", schema = "robot_collection")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ProcessedEventIdEntity {

    @Id
    @Column(name = "event_id", nullable = false, updatable = false, columnDefinition = "uuid")
    private UUID eventId;

    @Column(name = "processed_at", nullable = false, updatable = false)
    private OffsetDateTime processedAt;

    /**
     * 처리 완료 이벤트 ID 엔티티를 생성한다.
     *
     * @param eventId     CloudEvents 봉투 id 필드 값
     * @param processedAt 처리 완료 일시
     * @return 새로운 {@link ProcessedEventIdEntity}
     * @since 2026-05-19
     */
    public static ProcessedEventIdEntity of(final UUID eventId, final OffsetDateTime processedAt) {
        final ProcessedEventIdEntity entity = new ProcessedEventIdEntity();
        entity.eventId = eventId;
        entity.processedAt = processedAt;
        return entity;
    }
}
