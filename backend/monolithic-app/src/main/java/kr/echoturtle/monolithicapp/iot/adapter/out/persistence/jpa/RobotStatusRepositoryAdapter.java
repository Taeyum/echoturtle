package kr.echoturtle.monolithicapp.iot.adapter.out.persistence.jpa;

import kr.echoturtle.monolithicapp.iot.application.port.out.RobotStatusRepository;
import kr.echoturtle.monolithicapp.iot.domain.RobotStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;

/**
 * 로봇 상태 저장 Port 구현체 — JPA native query UPSERT 를 통해 PostgreSQL 에 갱신한다.
 *
 * @since 2026-05
 */
@Repository
@RequiredArgsConstructor
public class RobotStatusRepositoryAdapter implements RobotStatusRepository {

    private final RobotStatusJpaRepository jpaRepository;

    /**
     * 로봇 상태 도메인 엔티티를 device_id 기준 UPSERT 로 갱신한다.
     *
     * <p>stale guard 가 적용되어 있어 역전된 {@code statusOrderedAt} 도착 시 UPDATE 가 생략된다.
     * {@code statusOrderedAt} 은 정상 status 의 경우 {@code observedAt} 을 사용한다.</p>
     *
     * @param robotStatus 저장할 로봇 상태 도메인 엔티티
     * @since 2026-05
     */
    @Override
    public void upsert(final RobotStatus robotStatus) {
        final OffsetDateTime now = OffsetDateTime.now();
        this.jpaRepository.upsertByDeviceId(
                robotStatus.getId(),
                robotStatus.getDeviceId(),
                robotStatus.getState().name(),
                robotStatus.getBatteryPct(),
                null,
                robotStatus.getObservedAt(),
                now,
                robotStatus.getObservedAt()
        );
    }
}
