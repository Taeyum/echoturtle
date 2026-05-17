package kr.echoturtle.robotcollection.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import kr.echoturtle.robotcollection.infrastructure.persistence.enums.DetectionStatus;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.UUID;

import static lombok.AccessLevel.PRIVATE;
import static lombok.AccessLevel.PROTECTED;

/**
 * IoT 기기가 전송한 쓰레기 검출 이벤트를 robot-collection 스키마에 저장하는 read model entity.
 *
 * <p>{@code robot_collection.trash_detection} 테이블에 매핑된다.
 * {@code (device_id, trash_id)} 복합 UNIQUE 제약으로 at-least-once 전달 환경에서 멱등 삽입을 보장한다.</p>
 *
 * <p>{@code raid_id} 는 nullable 이다. MQTT 수신 시점에 {@code RobotDevice.currentRaidId} 를 attach 하며,
 * {@code raid_view} 와 FK 를 맺지 않는다. cross-service eventual consistency 전략에 따른다.</p>
 *
 * <p>PK 는 {@link #assignId()} {@code @PrePersist} 콜백에서 {@link UUID#randomUUID()} (UUIDv4) 로 발급한다.
 * UUIDv7 (시간 정렬 + B-Tree 단편화 최소화) 도입은 별도 follow-up — JUG (java-uuid-generator)
 * 의존성 추가 후 일괄 전환 예정.</p>
 *
 * <p>위치 정보({@link Position})와 크기 정보({@link Size})는 내포 record 로 선언하여
 * 관련 필드를 논리적으로 묶는다. JPA 매핑은 각 필드에 {@code @Column} 으로 직접 한다.</p>
 *
 * <p>V008 마이그레이션으로 size 컬럼명이 {@code size_w/h/d} 에서 {@code size_dx/dy/dz} 로 보정되었다.
 * Java 필드명 및 {@link Size} record 파라미터명 변경은 Story 12.04 에서 일괄 정합 예정.
 * 본 클래스는 {@code @Column(name=...)} 매핑만 V008 보정 결과에 맞춘다.</p>
 *
 * @since 2026-05-17
 */
@Entity
@Table(name = "trash_detection", schema = "robot_collection")
@Getter
@NoArgsConstructor(access = PROTECTED)
public class TrashDetectionEntity {

    /**
     * 3D 공간 좌표 기록.
     *
     * @param x X 좌표 (미터)
     * @param y Y 좌표 (미터)
     * @param z Z 좌표 (미터)
     * @since 2026-05-17
     */
    public record Position(double x, double y, double z) {
    }

    /**
     * 3D 바운딩 박스 크기 기록. nullable 필드를 허용하기 위해 {@link Double} wrapper 를 사용한다.
     *
     * <p>파라미터명 {@code w/h/d} 는 V008 이전 컬럼명 기준이다. wire 정합명 ({@code dx/dy/dz}) 으로의
     * 변경은 Story 12.04 에서 수행한다.</p>
     *
     * @param w 가로 (미터, DB 컬럼 size_dx), null 허용
     * @param h 세로 (미터, DB 컬럼 size_dy), null 허용
     * @param d 깊이 (미터, DB 컬럼 size_dz), null 허용
     * @since 2026-05-17
     */
    public record Size(Double w, Double h, Double d) {
    }

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "trash_id", nullable = false, updatable = false, length = 64)
    private String trashId;

    @Column(name = "device_id", nullable = false, updatable = false, length = 32)
    private String deviceId;

    @Column(name = "raid_id")
    private UUID raidId;

    @Column(name = "class_id", nullable = false)
    private int classId;

    @Column(name = "class_name", nullable = false, length = 64)
    private String className;

    @Enumerated(EnumType.STRING)
    @Column(name = "detection_status", nullable = false, length = 32)
    private DetectionStatus detectionStatus;

    @Column(name = "confidence", nullable = false, precision = 5, scale = 4)
    private double confidence;

    @Column(name = "position_x", nullable = false)
    private double positionX;

    @Column(name = "position_y", nullable = false)
    private double positionY;

    @Column(name = "position_z", nullable = false)
    private double positionZ;

    @Column(name = "position_frame_id", nullable = false, length = 32)
    private String positionFrameId;

    /** V008 RENAME size_w -> size_dx. Java 필드명은 Story 12.04 에서 변경 예정. */
    @Column(name = "size_dx")
    private Double sizeW;

    /** V008 RENAME size_h -> size_dy. Java 필드명은 Story 12.04 에서 변경 예정. */
    @Column(name = "size_dy")
    private Double sizeH;

    /** V008 RENAME size_d -> size_dz. Java 필드명은 Story 12.04 에서 변경 예정. */
    @Column(name = "size_dz")
    private Double sizeD;

    @Column(name = "image_url", columnDefinition = "TEXT")
    private String imageUrl;

    @Column(name = "observed_at", nullable = false)
    private OffsetDateTime observedAt;

    @Column(name = "received_at", nullable = false, updatable = false)
    private OffsetDateTime receivedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @Builder(access = PRIVATE)
    private TrashDetectionEntity(
            final String trashId,
            final String deviceId,
            final UUID raidId,
            final int classId,
            final String className,
            final DetectionStatus detectionStatus,
            final double confidence,
            final Position position,
            final String positionFrameId,
            final Size size,
            final String imageUrl,
            final OffsetDateTime observedAt,
            final OffsetDateTime receivedAt) {
        this.trashId = trashId;
        this.deviceId = deviceId;
        this.raidId = raidId;
        this.classId = classId;
        this.className = className;
        this.detectionStatus = detectionStatus;
        this.confidence = confidence;
        this.positionX = position.x();
        this.positionY = position.y();
        this.positionZ = position.z();
        this.positionFrameId = (positionFrameId != null) ? positionFrameId : "map";
        this.sizeW = (size != null) ? size.w() : null;
        this.sizeH = (size != null) ? size.h() : null;
        this.sizeD = (size != null) ? size.d() : null;
        this.imageUrl = imageUrl;
        this.observedAt = observedAt;
        this.receivedAt = receivedAt;
    }

    /**
     * 신규 {@code trash_detection} row 를 생성한다.
     *
     * <p>PK 는 {@code @PrePersist} 시점에 {@link UUID#randomUUID()} (UUIDv4) 로 자동 발급된다.
     * {@code created_at}/{@code updated_at} 도 동일 시점에 초기화된다.</p>
     *
     * <p>{@code positionFrameId} 가 null 이면 {@code "map"} 으로 기본값 처리된다.</p>
     *
     * @param trashId         기기 로컬 쓰레기 식별자
     * @param deviceId        IoT 기기 식별자
     * @param raidId          레이드 ID (nullable)
     * @param classId         검출 클래스 번호
     * @param className       검출 클래스 명칭
     * @param detectionStatus 초기 검출 상태
     * @param confidence      신뢰도 (0.0~1.0)
     * @param position        3D 위치 좌표
     * @param positionFrameId 위치 기준 좌표계 프레임 ID (null 시 "map")
     * @param size            3D 바운딩 박스 크기 (nullable)
     * @param imageUrl        캡처 이미지 URL (nullable)
     * @param observedAt      센서 관측 일시
     * @param receivedAt      서버 수신 일시
     * @return 새로운 {@link TrashDetectionEntity}
     * @since 2026-05-17
     */
    public static TrashDetectionEntity create(
            final String trashId,
            final String deviceId,
            final UUID raidId,
            final int classId,
            final String className,
            final DetectionStatus detectionStatus,
            final double confidence,
            final Position position,
            final String positionFrameId,
            final Size size,
            final String imageUrl,
            final OffsetDateTime observedAt,
            final OffsetDateTime receivedAt) {
        return TrashDetectionEntity.builder()
                .trashId(trashId)
                .deviceId(deviceId)
                .raidId(raidId)
                .classId(classId)
                .className(className)
                .detectionStatus(detectionStatus)
                .confidence(confidence)
                .position(position)
                .positionFrameId(positionFrameId)
                .size(size)
                .imageUrl(imageUrl)
                .observedAt(observedAt)
                .receivedAt(receivedAt)
                .build();
    }

    /**
     * {@code detection_status} 와 {@code updated_at} 을 갱신한다.
     *
     * <p>TRACKED 전환 시 confidence 갱신은 별도 메서드로 처리해야 한다.
     * 본 메서드는 상태 전이만 담당한다.</p>
     *
     * @param status    새 검출 상태
     * @param updatedAt 갱신 일시
     * @since 2026-05-17
     */
    public void applyDetectionStatus(final DetectionStatus status, final OffsetDateTime updatedAt) {
        this.detectionStatus = status;
        this.updatedAt = updatedAt;
    }

    /**
     * persist 직전에 PK ({@link UUID#randomUUID()}, UUIDv4) 와 audit 타임스탬프를 초기화한다.
     *
     * <p>UUIDv7 (시간 정렬 가능 + B-Tree 인덱스 단편화 최소화) 로의 전환은 별도 follow-up —
     * 본 시점에는 JUG 의존성 부재로 UUIDv4 사용. 호출자가 시간 순서 정렬을 가정해서는 안 된다.</p>
     *
     * @since 2026-05-17
     */
    @PrePersist
    protected void assignId() {
        if (this.id == null) {
            this.id = UUID.randomUUID();
        }
        final OffsetDateTime now = OffsetDateTime.now();
        if (this.createdAt == null) {
            this.createdAt = now;
        }
        if (this.updatedAt == null) {
            this.updatedAt = now;
        }
        if (this.receivedAt == null) {
            this.receivedAt = now;
        }
    }

    /**
     * 현재 위치 정보를 {@link Position} record 로 반환한다.
     *
     * @return 3D 위치 record
     * @since 2026-05-17
     */
    public Position getPosition() {
        return new Position(this.positionX, this.positionY, this.positionZ);
    }

    /**
     * 현재 크기 정보를 {@link Size} record 로 반환한다.
     * 세 필드 모두 null 이면 null 을 반환한다.
     *
     * @return 3D 크기 record, 또는 null
     * @since 2026-05-17
     */
    public Size getSize() {
        if (this.sizeW == null && this.sizeH == null && this.sizeD == null) {
            return null;
        }
        return new Size(this.sizeW, this.sizeH, this.sizeD);
    }
}
