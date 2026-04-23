package kr.echoturtle.monolithicapp.robotcollection.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.UUID;

/**
 * 수거 이벤트 Entity — 로봇이 쓰레기를 수거할 때마다 생성되는 도메인 이벤트 기록.
 *
 * <p>V1 schema {@code robot_collection_event} 테이블에 매핑된다.
 * PK(UUID)는 {@code UuidV7Generator}로 발급 후 빌더에 전달해야 한다.</p>
 *
 * @since 2026-04-23
 */
@Entity
@Table(
    name = "robot_collection_event",
    indexes = {
        @Index(name = "collection_event_raid_collected_idx", columnList = "raid_id, collected_at DESC"),
        @Index(name = "collection_event_tile_idx",           columnList = "tile_id, collected_at DESC")
    }
)
@Getter
@NoArgsConstructor(access = lombok.AccessLevel.PROTECTED)
public class CollectionEvent {

    @Id
    @JdbcTypeCode(SqlTypes.UUID)
    @Column(columnDefinition = "uuid")
    private UUID id;

    /** 수거를 수행한 로봇 디바이스 ID. */
    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "robot_id", nullable = false, columnDefinition = "uuid")
    private UUID robotDeviceId;

    /** 수거가 발생한 레이드 ID (nullable — 레이드 외 수거 시 null). */
    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "raid_id", columnDefinition = "uuid")
    private UUID raidId;

    @Enumerated(EnumType.STRING)
    @Column(name = "trash_type", nullable = false, length = 40)
    private TrashType trashType;

    /** 단일 수거 이벤트에서 수거한 쓰레기 개수 (기본값 1). */
    @Column(nullable = false)
    private Integer count;

    /** 수거 발생 시각 (UTC TIMESTAMPTZ). */
    @Column(name = "collected_at", nullable = false)
    private OffsetDateTime occurredAt;

    /** 히트맵 타일 식별자 문자열 (예: "{zoom}/{x}/{y}"). */
    @Column(name = "tile_id", nullable = false, length = 40)
    private String tileId;

    @Column(name = "collected_lat")
    private Double lat;

    @Column(name = "collected_lng")
    private Double lng;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    /**
     * 수거 이벤트 생성 빌더 생성자.
     *
     * @param id            이벤트 UUID (UuidV7Generator로 발급된 값. null이면 persist 시 {@link NullPointerException})
     * @param robotDeviceId 수거 로봇 디바이스 ID
     * @param raidId        레이드 ID. 레이드 외 수거 시 null 허용
     * @param trashType     수거된 쓰레기 유형
     * @param count         수거 개수. null이면 기본값 1로 설정
     * @param occurredAt    수거 발생 시각 (UTC)
     * @param tileId        히트맵 타일 식별자 문자열 (예: "{zoom}/{x}/{y}")
     * @param lat           수거 위치 위도 (nullable)
     * @param lng           수거 위치 경도 (nullable)
     * @since 2026-04-23
     */
    @Builder
    private CollectionEvent(
            final UUID id,
            final UUID robotDeviceId,
            final UUID raidId,
            final TrashType trashType,
            final Integer count,
            final OffsetDateTime occurredAt,
            final String tileId,
            final Double lat,
            final Double lng) {
        this.id = id;
        this.robotDeviceId = robotDeviceId;
        this.raidId = raidId;
        this.trashType = trashType;
        this.count = count != null ? count : 1;
        this.occurredAt = occurredAt;
        this.tileId = tileId;
        this.lat = lat;
        this.lng = lng;
    }

    /**
     * JPA persist 직전 호출 — {@code id} 미발급 버그를 조기에 탐지하고, {@code createdAt}을 자동 설정한다.
     *
     * @throws NullPointerException id가 null인 경우 — UuidV7Generator로 반드시 발급 후 빌더에 전달해야 한다.
     * @since 2026-04-23
     */
    @PrePersist
    protected void prePersist() {
        Objects.requireNonNull(this.id, "CollectionEvent.id는 persist 전에 반드시 설정되어야 합니다. UuidV7Generator를 사용하세요.");
        if (this.createdAt == null) {
            this.createdAt = OffsetDateTime.now();
        }
    }
}
