package kr.echoturtle.monolithicapp.iot.adapter.out.persistence.jpa;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/**
 * 로봇 위치 JPA Spring Data Repository.
 *
 * @since 2026-05
 */
public interface RobotPositionJpaRepository extends JpaRepository<RobotPositionJpaEntity, UUID> {

    /**
     * device_id 로 최신 로봇 위치 행을 조회한다.
     *
     * @param deviceId 디바이스 식별자
     * @return 로봇 위치 Entity (없으면 empty)
     * @since 2026-05
     */
    Optional<RobotPositionJpaEntity> findByDeviceId(String deviceId);

    /**
     * device_id 기준 로봇 위치를 UPSERT 한다.
     *
     * <p>observed_at stale guard: 기존 행의 {@code observed_at} 이 신규 값보다 최신인 경우
     * UPDATE 를 생략하여 늦게 도착한 retained 메시지로 인한 역전을 방지한다.</p>
     *
     * @param id         새 행 식별자 (UUIDv7)
     * @param deviceId   디바이스 식별자
     * @param frameId    좌표 기준 프레임
     * @param x          x 축 좌표
     * @param y          y 축 좌표
     * @param z          z 축 좌표
     * @param yaw        방향각 (nullable)
     * @param observedAt 디바이스 관측 시각
     * @param receivedAt backend 수신 시각
     * @since 2026-05
     */
    @Modifying
    @Query(value = """
            INSERT INTO robot_position
                (id, device_id, frame_id, x, y, z, yaw, observed_at, received_at, created_at, updated_at)
            VALUES
                (:id, :deviceId, :frameId, :x, :y, :z, :yaw, :observedAt, :receivedAt, NOW(), NOW())
            ON CONFLICT (device_id) DO UPDATE
            SET frame_id    = EXCLUDED.frame_id,
                x           = EXCLUDED.x,
                y           = EXCLUDED.y,
                z           = EXCLUDED.z,
                yaw         = EXCLUDED.yaw,
                observed_at = EXCLUDED.observed_at,
                received_at = EXCLUDED.received_at,
                updated_at  = NOW()
            WHERE robot_position.observed_at <= EXCLUDED.observed_at
            """, nativeQuery = true)
    void upsertByDeviceId(
            @Param("id") UUID id,
            @Param("deviceId") String deviceId,
            @Param("frameId") String frameId,
            @Param("x") double x,
            @Param("y") double y,
            @Param("z") double z,
            @Param("yaw") Double yaw,
            @Param("observedAt") OffsetDateTime observedAt,
            @Param("receivedAt") OffsetDateTime receivedAt
    );
}
