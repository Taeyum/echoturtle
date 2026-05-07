package kr.echoturtle.monolithicapp.iot.adapter.out.persistence.jpa;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.UUID;

import static lombok.AccessLevel.PROTECTED;

/**
 * 명령 확인 응답 JPA Entity — PostgreSQL {@code robot_command_ack} append-only 테이블에 매핑된다.
 *
 * <p>{@code command_id} UNIQUE 제약을 기반으로 at-least-once 중복 수신을 차단한다
 * ({@code ON CONFLICT (command_id) DO NOTHING} 패턴).</p>
 * <p>삭제/수정 없이 삽입만 수행하는 append-only 설계이므로 update 필드가 없다.</p>
 *
 * @since 2026-05
 */
@Getter
@Entity
@Table(name = "robot_command_ack")
@NoArgsConstructor(access = PROTECTED)
public class RobotCommandAckJpaEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "command_id", nullable = false, updatable = false)
    private UUID commandId;

    @Column(name = "device_id", nullable = false, length = 32)
    private String deviceId;

    @Column(name = "robot_id")
    private UUID robotId;

    @Column(name = "result", nullable = false, length = 16)
    private String result;

    @Column(name = "reason")
    private String reason;

    @Column(name = "observed_at", nullable = false)
    private OffsetDateTime observedAt;

    @Column(name = "received_at", nullable = false)
    private OffsetDateTime receivedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Builder
    private RobotCommandAckJpaEntity(
            final UUID id,
            final UUID commandId,
            final String deviceId,
            final UUID robotId,
            final String result,
            final String reason,
            final OffsetDateTime observedAt,
            final OffsetDateTime receivedAt,
            final OffsetDateTime createdAt
    ) {
        this.id = id;
        this.commandId = commandId;
        this.deviceId = deviceId;
        this.robotId = robotId;
        this.result = result;
        this.reason = reason;
        this.observedAt = observedAt;
        this.receivedAt = receivedAt;
        this.createdAt = createdAt;
    }
}
