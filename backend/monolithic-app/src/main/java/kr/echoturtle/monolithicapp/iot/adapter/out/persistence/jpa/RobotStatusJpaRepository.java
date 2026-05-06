package kr.echoturtle.monolithicapp.iot.adapter.out.persistence.jpa;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * 로봇 상태 JPA Spring Data Repository.
 *
 * @since 2026-05
 */
public interface RobotStatusJpaRepository extends JpaRepository<RobotStatusJpaEntity, UUID> {

    /**
     * device_id 기준 로봇 상태를 UPSERT 한다.
     *
     * @param id         새 행 식별자 (UUIDv7)
     * @param deviceId   디바이스 식별자
     * @param robotState 로봇 운영 상태 문자열
     * @param batteryPct 배터리 잔량 (nullable)
     * @param observedAt 관측 시각
     * @since 2026-05
     */
    @Modifying
    @Query(value = """
            INSERT INTO robot_status (id, device_id, robot_state, battery_pct, observed_at, created_at, updated_at)
            VALUES (:id, :deviceId, :robotState, :batteryPct, :observedAt, NOW(), NOW())
            ON CONFLICT (device_id) DO UPDATE
            SET robot_state = EXCLUDED.robot_state,
                battery_pct = EXCLUDED.battery_pct,
                observed_at = EXCLUDED.observed_at,
                updated_at = NOW()
            """, nativeQuery = true)
    void upsertByDeviceId(
            @Param("id") UUID id,
            @Param("deviceId") String deviceId,
            @Param("robotState") String robotState,
            @Param("batteryPct") Integer batteryPct,
            @Param("observedAt") OffsetDateTime observedAt
    );
}
