package kr.echoturtle.monolithicapp.iot.domain;

import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.UUID;

/**
 * 로봇 위치 도메인 엔티티 — 로봇의 최신 3D 위치 및 방향(yaw)을 보유한다.
 *
 * <p>PostgreSQL {@code robot_position} 에 device_id 기준 UPSERT 방식으로 최신 1행을 유지한다.</p>
 * <p>pose 토픽은 QoS 0이므로 손실 허용. 다음 frame 이 자연 갱신한다.</p>
 *
 * @since 2026-05
 */
public final class RobotPosition {

    private final UUID id;
    private final String deviceId;
    private final String frameId;
    private final double x;
    private final double y;
    private final double z;
    private final Double yaw;
    private final OffsetDateTime observedAt;

    /**
     * 모든 필드를 지정하여 RobotPosition 인스턴스를 생성한다.
     *
     * @param id         서버 측 UUIDv7 식별자
     * @param deviceId   IoT 디바이스 식별자
     * @param frameId    좌표 기준 프레임
     * @param x          x 축 좌표 (m)
     * @param y          y 축 좌표 (m)
     * @param z          z 축 좌표 (m)
     * @param yaw        방향각 (rad, nullable)
     * @param observedAt IoT 디바이스 관측 시각
     * @since 2026-05
     */
    public RobotPosition(
            final UUID id,
            final String deviceId,
            final String frameId,
            final double x,
            final double y,
            final double z,
            final Double yaw,
            final OffsetDateTime observedAt
    ) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.deviceId = Objects.requireNonNull(deviceId, "deviceId must not be null");
        this.frameId = Objects.requireNonNull(frameId, "frameId must not be null");
        this.x = x;
        this.y = y;
        this.z = z;
        this.yaw = yaw;
        this.observedAt = Objects.requireNonNull(observedAt, "observedAt must not be null");
    }

    /** @return 서버 측 UUIDv7 식별자 */
    public UUID getId() { return this.id; }

    /** @return IoT 디바이스 식별자 */
    public String getDeviceId() { return this.deviceId; }

    /** @return 좌표 기준 프레임 */
    public String getFrameId() { return this.frameId; }

    /** @return x 축 좌표 (m) */
    public double getX() { return this.x; }

    /** @return y 축 좌표 (m) */
    public double getY() { return this.y; }

    /** @return z 축 좌표 (m) */
    public double getZ() { return this.z; }

    /** @return 방향각 (rad, null 가능) */
    public Double getYaw() { return this.yaw; }

    /** @return IoT 디바이스 관측 시각 */
    public OffsetDateTime getObservedAt() { return this.observedAt; }
}
