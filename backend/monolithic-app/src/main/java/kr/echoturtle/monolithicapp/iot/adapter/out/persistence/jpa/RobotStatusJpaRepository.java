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
     * <p>status_ordered_at stale guard: 기존 행의 {@code status_ordered_at} 이 신규 값보다 최신인 경우
     * UPDATE 를 생략하여 늦게 도착한 retained 메시지로 인한 역전을 방지한다.</p>
     *
     * @param id              새 행 식별자 (UUIDv7)
     * @param deviceId        디바이스 식별자
     * @param robotState      로봇 운영 상태 문자열
     * @param batteryPct      배터리 잔량 (nullable)
     * @param reason          상태 사유 (nullable)
     * @param observedAt      디바이스 관측 시각
     * @param receivedAt      backend 수신 시각
     * @param statusOrderedAt stale guard 기준 시각
     * @since 2026-05
     */
    @Modifying
    @Query(value = """
            INSERT INTO robot_status
                (id, device_id, robot_state, battery_pct, reason,
                 observed_at, received_at, status_ordered_at, created_at, updated_at)
            VALUES
                (:id, :deviceId, :robotState, :batteryPct, :reason,
                 :observedAt, :receivedAt, :statusOrderedAt, NOW(), NOW())
            ON CONFLICT (device_id) DO UPDATE
            SET robot_state       = EXCLUDED.robot_state,
                battery_pct       = EXCLUDED.battery_pct,
                reason            = EXCLUDED.reason,
                observed_at       = EXCLUDED.observed_at,
                received_at       = EXCLUDED.received_at,
                status_ordered_at = EXCLUDED.status_ordered_at,
                updated_at        = NOW()
            WHERE robot_status.status_ordered_at <= EXCLUDED.status_ordered_at
            """, nativeQuery = true)
    void upsertByDeviceId(
            @Param("id") UUID id,
            @Param("deviceId") String deviceId,
            @Param("robotState") String robotState,
            @Param("batteryPct") Integer batteryPct,
            @Param("reason") String reason,
            @Param("observedAt") OffsetDateTime observedAt,
            @Param("receivedAt") OffsetDateTime receivedAt,
            @Param("statusOrderedAt") OffsetDateTime statusOrderedAt
    );
}
