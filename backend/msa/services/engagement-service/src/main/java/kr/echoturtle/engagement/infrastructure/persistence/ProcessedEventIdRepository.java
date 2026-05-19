package kr.echoturtle.engagement.infrastructure.persistence;

import kr.echoturtle.engagement.domain.ProcessedEventId;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

/**
 * Kafka consumer 처리 완료 이벤트 ID JPA Repository.
 *
 * <p>PK(event_id) INSERT 를 통해 at-least-once 환경에서의 중복 처리를 구조적으로 차단한다.
 * PK 충돌 시 {@link org.springframework.dao.DataIntegrityViolationException} 이 발생하며
 * consumer 는 이를 silent skip 신호로 사용한다.</p>
 *
 * @since 2026-05-19
 */
public interface ProcessedEventIdRepository extends JpaRepository<ProcessedEventId, UUID> {
}
