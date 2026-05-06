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
 * <p>{@code statusOrderedAt} 은 stale guard 기준 시각이다.
 * 정상 status 는 {@code observedAt}, LWT/DISCONNECTED 는 {@code receivedAt} 을 사용한다.</p>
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

    @Column(name = "reason")
    private String reason;

    @Column(name = "observed_at", nullable = false)
    private OffsetDateTime observedAt;

    @Column(name = "received_at", nullable = false)
    private OffsetDateTime receivedAt;

    @Column(name = "status_ordered_at", nullable = false)
    private OffsetDateTime statusOrderedAt;

    @Builder
    private RobotStatusJpaEntity(
            final UUID id,
            final String deviceId,
            final String robotState,
            final Integer batteryPct,
            final String reason,
            final OffsetDateTime observedAt,
            final OffsetDateTime receivedAt,
            final OffsetDateTime statusOrderedAt
    ) {
        this.id = id;
        this.deviceId = deviceId;
        this.robotState = robotState;
        this.batteryPct = batteryPct;
        this.reason = reason;
        this.observedAt = observedAt;
        this.receivedAt = receivedAt;
        this.statusOrderedAt = statusOrderedAt;
    }

    /**
     * 도메인 엔티티로부터 JPA Entity 를 생성한다.
     *
     * <p>{@code receivedAt} 은 호출 시점의 현재 시각을 사용한다.
     * {@code statusOrderedAt} 은 {@code observedAt} 과 동일하게 초기화된다.
     * LWT/DISCONNECTED 시나리오의 {@code statusOrderedAt = receivedAt} 분기는
     * 상위 서비스 계층에서 처리한다.</p>
     *
     * @param domain 변환 대상 도메인 엔티티
     * @return JPA Entity
     * @since 2026-05
     */
    public static RobotStatusJpaEntity from(final RobotStatus domain) {
        final OffsetDateTime now = OffsetDateTime.now();
        return RobotStatusJpaEntity.builder()
                .id(domain.getId())
                .deviceId(domain.getDeviceId())
                .robotState(domain.getState().name())
                .batteryPct(domain.getBatteryPct())
                .reason(null)
                .observedAt(domain.getObservedAt())
                .receivedAt(now)
                .statusOrderedAt(domain.getObservedAt())
                .build();
    }
}
