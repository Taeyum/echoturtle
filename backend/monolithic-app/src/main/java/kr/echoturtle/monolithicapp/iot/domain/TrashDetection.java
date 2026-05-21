package kr.echoturtle.monolithicapp.iot.domain;

import kr.echoturtle.monolithicapp.iot.domain.vo.DetectionStatus;
import kr.echoturtle.monolithicapp.iot.domain.vo.Position3D;
import kr.echoturtle.monolithicapp.iot.domain.vo.Size3D;

import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.UUID;

/**
 * 쓰레기 검출 도메인 엔티티 — IoT sensor payload 로부터 파생된 도메인 상태를 보유한다.
 *
 * <p>이벤트 원본은 MongoDB({@code iot_event_raw})에, 도메인 상태는 본 객체를 통해
 * PostgreSQL({@code trash_detection})에 저장한다.</p>
 * <p>{@code trashId}는 UNIQUE constraint dedup 키로 사용된다.</p>
 *
 * @since 2026-05
 */
public final class TrashDetection {

    private final UUID id;
    private final String trashId;
    private final String deviceId;
    private final int classId;
    private final String className;
    private final Position3D position;
    private final Size3D size;
    private final double confidence;
    private DetectionStatus status;
    private String assignedRobot;
    private final OffsetDateTime observedAt;
    private final UUID raidId;
    private final String imageUrl;

    /**
     * 모든 필드를 지정하여 TrashDetection 인스턴스를 생성한다.
     *
     * @param id            서버 측 UUIDv7 식별자
     * @param trashId       IoT 디바이스가 발행한 쓰레기 식별자
     * @param deviceId      IoT 디바이스 식별자
     * @param classId       쓰레기 분류 코드
     * @param className     쓰레기 분류 이름
     * @param position      3D 위치
     * @param size          3D 크기 (nullable)
     * @param confidence    검출 신뢰도 (0.0 ~ 1.0)
     * @param status        검출 상태
     * @param assignedRobot 담당 로봇 이름 (nullable)
     * @param observedAt    IoT 디바이스 관측 시각
     * @param raidId        수신 시점에 attach 된 raid 식별자 (nullable — raid 미연결 detection)
     * @since 2026-05
     */
    public TrashDetection(
            final UUID id,
            final String trashId,
            final String deviceId,
            final int classId,
            final String className,
            final Position3D position,
            final Size3D size,
            final double confidence,
            final DetectionStatus status,
            final String assignedRobot,
            final OffsetDateTime observedAt,
            final UUID raidId,
            final String imageUrl
    ) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.trashId = Objects.requireNonNull(trashId, "trashId must not be null");
        this.deviceId = Objects.requireNonNull(deviceId, "deviceId must not be null");
        this.classId = classId;
        this.className = Objects.requireNonNull(className, "className must not be null");
        this.position = Objects.requireNonNull(position, "position must not be null");
        this.size = size;
        this.confidence = confidence;
        this.status = Objects.requireNonNull(status, "status must not be null");
        this.assignedRobot = assignedRobot;
        this.observedAt = Objects.requireNonNull(observedAt, "observedAt must not be null");
        this.raidId = raidId;
        this.imageUrl = imageUrl == null || imageUrl.isBlank() ? null : imageUrl;
    }

    /** @return 서버 측 UUIDv7 식별자 */
    public UUID getId() { return this.id; }

    /** @return IoT 디바이스가 발행한 쓰레기 식별자 */
    public String getTrashId() { return this.trashId; }

    /** @return IoT 디바이스 식별자 */
    public String getDeviceId() { return this.deviceId; }

    /** @return 쓰레기 분류 코드 */
    public int getClassId() { return this.classId; }

    /** @return 쓰레기 분류 이름 */
    public String getClassName() { return this.className; }

    /** @return 3D 위치 */
    public Position3D getPosition() { return this.position; }

    /** @return 3D 크기 (null 가능) */
    public Size3D getSize() { return this.size; }

    /** @return 검출 신뢰도 (0.0 ~ 1.0) */
    public double getConfidence() { return this.confidence; }

    /** @return 검출 상태 */
    public DetectionStatus getStatus() { return this.status; }

    /** @return 담당 로봇 이름 (null 가능) */
    public String getAssignedRobot() { return this.assignedRobot; }

    /** @return IoT 디바이스 관측 시각 */
    public OffsetDateTime getObservedAt() { return this.observedAt; }

    /** @return 수신 시점에 attach 된 raid 식별자 (raid 미연결 detection 이면 null) */
    public UUID getRaidId() { return this.raidId; }

    /** @return IoT 감지 프레임 이미지 URL */
    public String getImageUrl() { return this.imageUrl; }
}
