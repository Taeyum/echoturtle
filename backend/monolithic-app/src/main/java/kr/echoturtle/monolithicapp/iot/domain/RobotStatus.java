package kr.echoturtle.monolithicapp.iot.domain;

import kr.echoturtle.monolithicapp.iot.domain.vo.RobotState;

import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.UUID;

/**
 * 로봇 상태 도메인 엔티티 — 로봇의 운영 상태와 배터리 잔량을 보유한다.
 *
 * <p>PostgreSQL {@code robot_status} 에 device_id 기준 UPSERT 방식으로 최신 1행을 유지한다.</p>
 * <p>status 토픽은 retained + LWT. DISCONNECTED 상태는 broker 가 자동 발행한다.</p>
 * <p>{@code statusOrderedAt} 은 stale guard 기준 시각이다.
 * 정상 status 는 {@code observedAt}, LWT/DISCONNECTED 는 {@code receivedAt} 을 사용한다.</p>
 *
 * @since 2026-05
 */
public final class RobotStatus {

    private final UUID id;
    private final String deviceId;
    private final RobotState state;
    private final Integer batteryPct;
    private final OffsetDateTime observedAt;
    private final OffsetDateTime receivedAt;
    private final OffsetDateTime statusOrderedAt;

    /**
     * 모든 필드를 지정하여 RobotStatus 인스턴스를 생성한다.
     *
     * @param id              서버 측 UUIDv7 식별자
     * @param deviceId        IoT 디바이스 식별자
     * @param state           로봇 운영 상태
     * @param batteryPct      배터리 잔량 0~100 (nullable — LWT 시 null 가능)
     * @param observedAt      IoT 디바이스 관측 시각
     * @param receivedAt      서버 수신 시각
     * @param statusOrderedAt stale guard 기준 시각 (정상: observedAt, LWT/DISCONNECTED: receivedAt)
     * @since 2026-05
     */
    public RobotStatus(
            final UUID id,
            final String deviceId,
            final RobotState state,
            final Integer batteryPct,
            final OffsetDateTime observedAt,
            final OffsetDateTime receivedAt,
            final OffsetDateTime statusOrderedAt
    ) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.deviceId = Objects.requireNonNull(deviceId, "deviceId must not be null");
        this.state = Objects.requireNonNull(state, "state must not be null");
        this.batteryPct = batteryPct;
        this.observedAt = Objects.requireNonNull(observedAt, "observedAt must not be null");
        this.receivedAt = Objects.requireNonNull(receivedAt, "receivedAt must not be null");
        this.statusOrderedAt = Objects.requireNonNull(statusOrderedAt, "statusOrderedAt must not be null");
    }

    /** @return 서버 측 UUIDv7 식별자 */
    public UUID getId() { return this.id; }

    /** @return IoT 디바이스 식별자 */
    public String getDeviceId() { return this.deviceId; }

    /** @return 로봇 운영 상태 */
    public RobotState getState() { return this.state; }

    /** @return 배터리 잔량 0~100 (null 가능) */
    public Integer getBatteryPct() { return this.batteryPct; }

    /** @return IoT 디바이스 관측 시각 */
    public OffsetDateTime getObservedAt() { return this.observedAt; }

    /** @return 서버 수신 시각 */
    public OffsetDateTime getReceivedAt() { return this.receivedAt; }

    /** @return stale guard 기준 시각 (정상: observedAt, LWT/DISCONNECTED: receivedAt) */
    public OffsetDateTime getStatusOrderedAt() { return this.statusOrderedAt; }
}
