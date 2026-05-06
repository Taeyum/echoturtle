package kr.echoturtle.monolithicapp.iot.adapter.out.persistence.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

/**
 * 쓰레기 검출 JPA Spring Data Repository.
 *
 * @since 2026-05
 */
public interface TrashDetectionJpaRepository extends JpaRepository<TrashDetectionJpaEntity, UUID> {
}
