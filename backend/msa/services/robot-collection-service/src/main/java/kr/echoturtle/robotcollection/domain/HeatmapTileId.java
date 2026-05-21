package kr.echoturtle.robotcollection.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.io.Serializable;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/**
 * {@link HeatmapTile}의 복합 PK 임베디드 ID.
 *
 * <p>V001 DDL PRIMARY KEY (tile_id, tile_day, raid_id, trash_type) 일치를 위해
 * 4컬럼 복합 PK를 채택하였다.</p>
 *
 * @since 2026-05-12
 */
@Embeddable
public class HeatmapTileId implements Serializable {

    /** 히트맵 타일 문자열 식별자 (예: "{zoom}/{x}/{y}"). */
    @Column(name = "tile_id", nullable = false, length = 40)
    private String tileId;

    /** 타일이 집계된 날짜 (KST 기준). */
    @Column(name = "tile_day", nullable = false)
    private LocalDate tileDay;

    /**
     * 해당 레이드 ID. heatmap_tiles 집계는 raid 단위만 지원한다.
     * engagement-service 소유 — opaque UUID reference.
     */
    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "raid_id", nullable = false, columnDefinition = "uuid")
    private UUID raidId;

    /** 쓰레기 유형 문자열 (TrashType enum 이름). */
    @Column(name = "trash_type", nullable = false, length = 40)
    private String trashType;

    /** JPA 전용 보호 기본 생성자. */
    protected HeatmapTileId() {
    }

    /**
     * 복합 PK 생성자.
     *
     * @param tileId    타일 식별자
     * @param tileDay   집계 날짜
     * @param raidId    레이드 ID
     * @param trashType 쓰레기 유형 문자열
     * @since 2026-05-12
     */
    public HeatmapTileId(
            final String tileId,
            final LocalDate tileDay,
            final UUID raidId,
            final String trashType) {
        this.tileId = tileId;
        this.tileDay = tileDay;
        this.raidId = raidId;
        this.trashType = trashType;
    }

    /**
     * 히트맵 타일 식별자 문자열을 반환한다.
     *
     * @return 타일 식별자 (예: "{zoom}/{x}/{y}")
     */
    public String getTileId() {
        return this.tileId;
    }

    /**
     * 타일 집계 기준 날짜를 반환한다.
     *
     * @return 집계 기준 날짜 (KST)
     */
    public LocalDate getTileDay() {
        return this.tileDay;
    }

    /**
     * 레이드 ID를 반환한다.
     *
     * @return 레이드 ID
     */
    public UUID getRaidId() {
        return this.raidId;
    }

    /**
     * 쓰레기 유형 문자열을 반환한다.
     *
     * @return 쓰레기 유형 문자열
     */
    public String getTrashType() {
        return this.trashType;
    }

    @Override
    public boolean equals(final Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof HeatmapTileId other)) {
            return false;
        }
        return Objects.equals(this.tileId, other.tileId)
                && Objects.equals(this.tileDay, other.tileDay)
                && Objects.equals(this.raidId, other.raidId)
                && Objects.equals(this.trashType, other.trashType);
    }

    @Override
    public int hashCode() {
        return Objects.hash(this.tileId, this.tileDay, this.raidId, this.trashType);
    }
}
