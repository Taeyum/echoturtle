package kr.echoturtle.monolithicapp.iot.adapter.out.persistence.jpa;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * 명령 확인 응답 JPA Spring Data Repository.
 *
 * @since 2026-05
 */
public interface RobotCommandAckJpaRepository extends JpaRepository<RobotCommandAckJpaEntity, UUID> {

    /**
     * {@code command_id} UNIQUE 제약을 활용한 idempotent 삽입을 수행한다.
     *
     * <p>동일 {@code command_id} 가 이미 존재하면 삽입을 무시하여 중복 ack 를 차단한다.</p>
     *
     * @param id         새 행 식별자 (UUIDv7)
     * @param commandId  서버가 발행한 명령 식별자 (dedup key)
     * @param deviceId   IoT 디바이스 식별자
     * @param robotId    로봇 식별자 (nullable)
     * @param result     응답 결과 (ACK / NACK / TIMEOUT)
     * @param reason     응답 상세 사유 (nullable)
     * @param observedAt IoT 디바이스 응답 시각
     * @param receivedAt backend 수신 시각
     * @return 삽입된 행 수 (0 = command_id 중복으로 dedup 처리됨)
     * @since 2026-05
     */
    @Modifying
    @Query(value = """
            INSERT INTO robot_command_ack
                (id, command_id, device_id, robot_id, result, reason,
                 observed_at, received_at, created_at)
            VALUES
                (:id, :commandId, :deviceId, :robotId, :result, :reason,
                 :observedAt, :receivedAt, NOW())
            ON CONFLICT (command_id) DO NOTHING
            """, nativeQuery = true)
    int insertIgnoreDuplicate(
            @Param("id") UUID id,
            @Param("commandId") UUID commandId,
            @Param("deviceId") String deviceId,
            @Param("robotId") UUID robotId,
            @Param("result") String result,
            @Param("reason") String reason,
            @Param("observedAt") OffsetDateTime observedAt,
            @Param("receivedAt") OffsetDateTime receivedAt
    );
}
