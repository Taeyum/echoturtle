package kr.echoturtle.monolithicapp.iot.adapter.out.persistence.jpa;

import kr.echoturtle.monolithicapp.iot.application.port.out.RobotPositionRepository;
import kr.echoturtle.monolithicapp.iot.domain.RobotPosition;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;

/**
 * 로봇 위치 저장 Port 구현체 — JPA native query UPSERT 를 통해 PostgreSQL 에 갱신한다.
 *
 * @since 2026-05
 */
@Repository
@RequiredArgsConstructor
public class RobotPositionRepositoryAdapter implements RobotPositionRepository {

    private final RobotPositionJpaRepository jpaRepository;

    /**
     * 로봇 위치 도메인 엔티티를 device_id 기준 UPSERT 로 갱신한다.
     *
     * <p>stale guard 가 적용되어 있어 역전된 {@code observedAt} 도착 시 UPDATE 가 생략된다.</p>
     *
     * @param robotPosition 저장할 로봇 위치 도메인 엔티티
     * @since 2026-05
     */
    @Override
    public void upsert(final RobotPosition robotPosition) {
        this.jpaRepository.upsertByDeviceId(
                robotPosition.getId(),
                robotPosition.getDeviceId(),
                robotPosition.getFrameId(),
                robotPosition.getX(),
                robotPosition.getY(),
                robotPosition.getZ(),
                robotPosition.getYaw(),
                robotPosition.getObservedAt(),
                OffsetDateTime.now()
        );
    }
}
