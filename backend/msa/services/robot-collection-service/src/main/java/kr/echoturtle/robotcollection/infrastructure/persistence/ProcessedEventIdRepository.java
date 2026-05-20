package kr.echoturtle.robotcollection.infrastructure.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

/**
 * Kafka consumer 처리 완료 이벤트 ID JPA Repository (robot-collection 스키마).
 *
 * @since 2026-05-19
 */
public interface ProcessedEventIdRepository extends JpaRepository<ProcessedEventIdEntity, UUID> {
}
