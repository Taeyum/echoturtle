package kr.echoturtle.monolithicapp.iot.adapter.out.persistence.jpa;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import kr.echoturtle.monolithicapp.common.persistence.BaseEntity;
import kr.echoturtle.monolithicapp.iot.domain.RobotPosition;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.UUID;

import static lombok.AccessLevel.PROTECTED;

/**
 * 로봇 위치 JPA Entity — PostgreSQL {@code robot_position} 테이블에 매핑된다.
 *
 * <p>device_id 기준 UPSERT 로 최신 1행만 유지한다.</p>
 * <p>{@code receivedAt} 은 backend 가 MQTT broker 로부터 메시지를 수신한 시각이다.</p>
 *
 * @since 2026-05
 */
@Getter
@Entity
@Table(name = "robot_position")
@NoArgsConstructor(access = PROTECTED)
public class RobotPositionJpaEntity extends BaseEntity {

    @Id
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @Column(name = "device_id", nullable = false, length = 32)
    private String deviceId;

    @Column(name = "frame_id", nullable = false, length = 32)
    private String frameId;

    @Column(name = "x", nullable = false)
    private double x;

    @Column(name = "y", nullable = false)
    private double y;

    @Column(name = "z", nullable = false)
    private double z;

    @Column(name = "yaw")
    private Double yaw;

    @Column(name = "observed_at", nullable = false)
    private OffsetDateTime observedAt;

    @Column(name = "received_at", nullable = false)
    private OffsetDateTime receivedAt;

    @Builder
    private RobotPositionJpaEntity(
            final UUID id,
            final String deviceId,
            final String frameId,
            final double x,
            final double y,
            final double z,
            final Double yaw,
            final OffsetDateTime observedAt,
            final OffsetDateTime receivedAt
    ) {
        this.id = id;
        this.deviceId = deviceId;
        this.frameId = frameId;
        this.x = x;
        this.y = y;
        this.z = z;
        this.yaw = yaw;
        this.observedAt = observedAt;
        this.receivedAt = receivedAt;
    }

    /**
     * 도메인 엔티티로부터 JPA Entity 를 생성한다.
     *
     * <p>{@code receivedAt} 은 호출 시점의 현재 시각을 사용한다.</p>
     *
     * @param domain 변환 대상 도메인 엔티티
     * @return JPA Entity
     * @since 2026-05
     */
    public static RobotPositionJpaEntity from(final RobotPosition domain) {
        return RobotPositionJpaEntity.builder()
                .id(domain.getId())
                .deviceId(domain.getDeviceId())
                .frameId(domain.getFrameId())
                .x(domain.getX())
                .y(domain.getY())
                .z(domain.getZ())
                .yaw(domain.getYaw())
                .observedAt(domain.getObservedAt())
                .receivedAt(OffsetDateTime.now())
                .build();
    }
}
