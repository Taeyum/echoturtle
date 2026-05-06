package kr.echoturtle.monolithicapp.iot.adapter.out.persistence.jpa;

import kr.echoturtle.monolithicapp.iot.application.port.out.TrashDetectionRepository;
import kr.echoturtle.monolithicapp.iot.domain.TrashDetection;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

/**
 * 쓰레기 검출 도메인 저장 Port 구현체 — JPA 를 통해 PostgreSQL 에 저장한다.
 *
 * @since 2026-05
 */
@Repository
@RequiredArgsConstructor
public class TrashDetectionRepositoryAdapter implements TrashDetectionRepository {

    private final TrashDetectionJpaRepository jpaRepository;

    /**
     * 쓰레기 검출 도메인 엔티티를 JPA Entity 로 변환하여 저장한다.
     *
     * @param trashDetection 저장할 도메인 엔티티
     * @since 2026-05
     */
    @Override
    public void save(final TrashDetection trashDetection) {
        this.jpaRepository.save(TrashDetectionJpaEntity.from(trashDetection));
    }
}
