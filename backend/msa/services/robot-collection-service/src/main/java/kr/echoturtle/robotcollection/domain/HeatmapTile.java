package kr.echoturtle.robotcollection.domain;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

/**
 * 히트맵 타일 집계 Entity — 레이드/날짜/쓰레기 유형별 수거 횟수를 XYZ 타일 단위로 집계한다.
 *
 * <p>복합 PK {@link HeatmapTileId}는 (tile_id, tile_day, raid_id, trash_type) 4컬럼 구성이다.</p>
 *
 * <p><b>동시성 주의</b>: {@link #increment} 호출 시 동시 갱신 lost update 위험이 있다.
 * write path 구현(PostgreSQL UPSERT 또는 Pessimistic Lock) 전까지 이 메서드를 직접 호출하지 않는다.</p>
 *
 * @since 2026-05-12
 */
@Entity
@Table(
        name = "heatmap_tiles",
        schema = "robot_collection",
        indexes = {
                @Index(name = "heatmap_raid_day_idx", columnList = "raid_id, tile_day")
        }
)
@Getter
@NoArgsConstructor(access = lombok.AccessLevel.PROTECTED)
public class HeatmapTile {

    @EmbeddedId
    private HeatmapTileId id;

    /** 타일 중심 위도. */
    @Column(name = "tile_lat", nullable = false)
    private Double tileLat;

    /** 타일 중심 경도. */
    @Column(name = "tile_lng", nullable = false)
    private Double tileLng;

    /** 누적 수거 횟수. */
    @Column(nullable = false)
    private Integer count;

    /** 밀도 등급. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 8)
    private DensityLevel density;

    /** 마지막 갱신 시각 (UTC). */
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    /**
     * 히트맵 타일을 생성한다.
     *
     * @param id      복합 PK
     * @param tileLat 타일 중심 위도
     * @param tileLng 타일 중심 경도
     * @param count   초기 수거 횟수. null 이면 0
     * @param density 밀도 등급. null 이면 {@link DensityLevel#LOW}
     * @since 2026-05-12
     */
    public HeatmapTile(
            final HeatmapTileId id,
            final Double tileLat,
            final Double tileLng,
            final Integer count,
            final DensityLevel density) {
        this.id = id;
        this.tileLat = tileLat;
        this.tileLng = tileLng;
        this.count = count != null ? count : 0;
        this.density = density != null ? density : DensityLevel.LOW;
        this.updatedAt = OffsetDateTime.now();
    }

    /**
     * 수거 횟수를 증가시키고 밀도 등급을 재산정한다.
     *
     * <p>동시 호출 시 lost update가 발생할 수 있다.
     * write path 구현(PostgreSQL UPSERT 또는 Pessimistic Lock) 전까지 이 메서드를 직접 호출하지 않는다.</p>
     *
     * @param delta 증가량. 양수이어야 한다
     * @throws IllegalArgumentException delta 가 0 이하인 경우
     * @since 2026-05-12
     */
    public void increment(final int delta) {
        if (delta <= 0) {
            throw new IllegalArgumentException("delta는 양수이어야 합니다. 실제값: " + delta);
        }
        this.count = this.count + delta;
        this.density = computeDensity(this.count);
        this.updatedAt = OffsetDateTime.now();
    }

    private static DensityLevel computeDensity(final int count) {
        if (count >= 20) {
            return DensityLevel.HIGH;
        }
        if (count >= 5) {
            return DensityLevel.MEDIUM;
        }
        return DensityLevel.LOW;
    }
}
