package kr.echoturtle.monolithicapp.iot.adapter.out.persistence.jpa;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import kr.echoturtle.monolithicapp.common.persistence.BaseEntity;
import kr.echoturtle.monolithicapp.iot.domain.RobotStatus;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.UUID;

import static lombok.AccessLevel.PROTECTED;

/**
 * 로봇 상태 JPA Entity — PostgreSQL {@code robot_status} 테이블에 매핑된다.
 *
 * <p>device_id 기준 UPSERT 로 최신 1행만 유지한다.</p>
 *
 * @since 2026-05
 */
@Getter
@Entity
@Table(name = "robot_status")
@NoArgsConstructor(access = PROTECTED)
public class RobotStatusJpaEntity extends BaseEntity {

    @Id
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @Column(name = "device_id", nullable = false, length = 32)
    private String deviceId;

    @Column(name = "robot_state", nullable = false, length = 32)
    private String robotState;

    @Column(name = "battery_pct")
    private Integer batteryPct;

    @Column(name = "observed_at", nullable = false)
    private OffsetDateTime observedAt;

    @Builder
    private RobotStatusJpaEntity(
            final UUID id,
            final String deviceId,
            final String robotState,
            final Integer batteryPct,
            final OffsetDateTime observedAt
    ) {
        this.id = id;
        this.deviceId = deviceId;
        this.robotState = robotState;
        this.batteryPct = batteryPct;
        this.observedAt = observedAt;
    }

    /**
     * 도메인 엔티티로부터 JPA Entity 를 생성한다.
     *
     * @param domain 변환 대상 도메인 엔티티
     * @return JPA Entity
     * @since 2026-05
     */
    public static RobotStatusJpaEntity from(final RobotStatus domain) {
        return RobotStatusJpaEntity.builder()
                .id(domain.getId())
                .deviceId(domain.getDeviceId())
                .robotState(domain.getState().name())
                .batteryPct(domain.getBatteryPct())
                .observedAt(domain.getObservedAt())
                .build();
    }
}
