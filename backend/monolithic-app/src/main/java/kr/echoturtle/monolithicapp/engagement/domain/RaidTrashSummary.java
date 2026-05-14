package kr.echoturtle.monolithicapp.engagement.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import kr.echoturtle.monolithicapp.robotcollection.domain.TrashType;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * 레이드별 쓰레기 유형 집계 projection 엔티티.
 *
 * <p>{@code raid_trash_summary} 테이블에 매핑된다.</p>
 * <p>(raid_id, trash_type) 복합 PK — {@code CollectionRecordedEvent} AFTER_COMMIT 리스너가 UPSERT로 증분한다.</p>
 *
 * @since 2026-05-13
 */
@Entity
@Table(
        name = "raid_trash_summary",
        indexes = @Index(name = "raid_trash_summary_raid_idx", columnList = "raid_id")
)
@IdClass(RaidTrashSummaryId.class)
@Getter
@NoArgsConstructor(access = lombok.AccessLevel.PROTECTED)
public class RaidTrashSummary {

    @Id
    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "raid_id", nullable = false, columnDefinition = "uuid")
    private UUID raidId;

    @Id
    @Enumerated(EnumType.STRING)
    @Column(name = "trash_type", nullable = false)
    private TrashType trashType;

    @Column(nullable = false)
    private Integer count;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    /**
     * 레이드-쓰레기 집계 행 생성 빌더 생성자.
     *
     * @param raidId    레이드 ID
     * @param trashType 쓰레기 유형
     * @param count     수거 횟수
     * @param updatedAt 최종 갱신 시각
     * @since 2026-05-13
     */
    @Builder
    private RaidTrashSummary(
            final UUID raidId,
            final TrashType trashType,
            final Integer count,
            final OffsetDateTime updatedAt) {
        this.raidId = raidId;
        this.trashType = trashType;
        this.count = count;
        this.updatedAt = updatedAt;
    }
}
