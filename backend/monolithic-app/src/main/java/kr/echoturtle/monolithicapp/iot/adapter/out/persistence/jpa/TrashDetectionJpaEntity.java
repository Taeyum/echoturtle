package kr.echoturtle.monolithicapp.iot.adapter.out.persistence.jpa;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import kr.echoturtle.monolithicapp.common.persistence.BaseEntity;
import kr.echoturtle.monolithicapp.iot.domain.TrashDetection;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

import static lombok.AccessLevel.PROTECTED;

/**
 * 쓰레기 검출 JPA Entity — PostgreSQL {@code trash_detection} 테이블에 매핑된다.
 *
 * <p>도메인 엔티티({@link TrashDetection})와 분리된 영속성 전용 객체.</p>
 * <p>{@code receivedAt} 은 backend 가 MQTT broker 로부터 메시지를 수신한 시각이다.</p>
 *
 * @since 2026-05
 */
@Getter
@Entity
@Table(name = "trash_detection")
@NoArgsConstructor(access = PROTECTED)
public class TrashDetectionJpaEntity extends BaseEntity {

    @Id
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @Column(name = "trash_id", nullable = false, length = 64)
    private String trashId;

    @Column(name = "device_id", nullable = false, length = 32)
    private String deviceId;

    @Column(name = "class_id", nullable = false)
    private int classId;

    @Column(name = "class_name", nullable = false, length = 64)
    private String className;

    @Column(name = "position_frame_id", nullable = false, length = 32)
    private String positionFrameId;

    @Column(name = "position_x", nullable = false)
    private double positionX;

    @Column(name = "position_y", nullable = false)
    private double positionY;

    @Column(name = "position_z", nullable = false)
    private double positionZ;

    @Column(name = "size_dx")
    private Double sizeDx;

    @Column(name = "size_dy")
    private Double sizeDy;

    @Column(name = "size_dz")
    private Double sizeDz;

    @Column(name = "confidence", nullable = false, precision = 4, scale = 3)
    private BigDecimal confidence;

    @Column(name = "detection_status", nullable = false, length = 32)
    private String detectionStatus;

    @Column(name = "assigned_robot", length = 32)
    private String assignedRobot;

    @Column(name = "observed_at", nullable = false)
    private OffsetDateTime observedAt;

    @Column(name = "received_at", nullable = false)
    private OffsetDateTime receivedAt;

    @Column(name = "raid_id")
    private UUID raidId;

    @Column(name = "image_url", columnDefinition = "text")
    private String imageUrl;

    @Builder
    private TrashDetectionJpaEntity(
            final UUID id,
            final String trashId,
            final String deviceId,
            final int classId,
            final String className,
            final String positionFrameId,
            final double positionX,
            final double positionY,
            final double positionZ,
            final Double sizeDx,
            final Double sizeDy,
            final Double sizeDz,
            final BigDecimal confidence,
            final String detectionStatus,
            final String assignedRobot,
            final OffsetDateTime observedAt,
            final OffsetDateTime receivedAt,
            final UUID raidId,
            final String imageUrl
    ) {
        this.id = id;
        this.trashId = trashId;
        this.deviceId = deviceId;
        this.classId = classId;
        this.className = className;
        this.positionFrameId = positionFrameId;
        this.positionX = positionX;
        this.positionY = positionY;
        this.positionZ = positionZ;
        this.sizeDx = sizeDx;
        this.sizeDy = sizeDy;
        this.sizeDz = sizeDz;
        this.confidence = confidence;
        this.detectionStatus = detectionStatus;
        this.assignedRobot = assignedRobot;
        this.observedAt = observedAt;
        this.receivedAt = receivedAt;
        this.raidId = raidId;
        this.imageUrl = imageUrl;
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
    public static TrashDetectionJpaEntity from(final TrashDetection domain) {
        final boolean hasSize = domain.getSize() != null;
        return TrashDetectionJpaEntity.builder()
                .id(domain.getId())
                .trashId(domain.getTrashId())
                .deviceId(domain.getDeviceId())
                .classId(domain.getClassId())
                .className(domain.getClassName())
                .positionFrameId(domain.getPosition().frameId())
                .positionX(domain.getPosition().x())
                .positionY(domain.getPosition().y())
                .positionZ(domain.getPosition().z())
                .sizeDx(hasSize ? domain.getSize().dx() : null)
                .sizeDy(hasSize ? domain.getSize().dy() : null)
                .sizeDz(hasSize ? domain.getSize().dz() : null)
                .confidence(BigDecimal.valueOf(domain.getConfidence()))
                .detectionStatus(domain.getStatus().name())
                .assignedRobot(domain.getAssignedRobot())
                .observedAt(domain.getObservedAt())
                .receivedAt(OffsetDateTime.now())
                .raidId(domain.getRaidId())
                .imageUrl(domain.getImageUrl())
                .build();
    }
}
