package kr.echoturtle.chatmedia.infrastructure.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Kafka consumer 멱등성 처리 JPA Repository.
 *
 * <p>CloudEvent id 기반으로 이미 처리한 이벤트를 조회하여 중복 처리를 방지한다.</p>
 *
 * @since 2026-05-12
 */
public interface ProcessedEventRepository extends JpaRepository<ProcessedEventEntity, String> {
}
