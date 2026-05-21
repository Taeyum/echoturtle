package kr.echoturtle.engagement.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * 레이드 별 쓰레기 종류 집계 엔티티.
 *
 * <p>{@code engagement.raid_trash_summary} 테이블에 매핑된다.
 * 복합 PK {@code (raid_id, trash_type)} 으로 UPSERT 방식 누적 집계를 지원한다.</p>
 *
 * <p>count 와 updated_at 모두 {@code upsertIncrement} native UPSERT query 에서 직접 갱신하므로
 * JPA dirty-checking 또는 lifecycle callback 을 사용하지 않는다. 본 엔티티는 read-only 조회용이며
 * 쓰기 경로는 항상 native query 를 거친다.</p>
 *
 * @since 2026-05-13
 */
@Entity
@Table(name = "raid_trash_summary", schema = "engagement")
@IdClass(RaidTrashSummaryId.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RaidTrashSummary {

    @Id
    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "raid_id", nullable = false, columnDefinition = "uuid")
    private UUID raidId;

    @Id
    @Enumerated(EnumType.STRING)
    @Column(name = "trash_type", nullable = false, length = 16)
    private TrashType trashType;

    @Column(nullable = false)
    private Integer count;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    /**
     * 빌더 생성자 — 신규 집계 행 생성에 사용한다.
     *
     * @param raidId    레이드 ID
     * @param trashType 쓰레기 종류
     * @param count     초기 카운트
     * @param updatedAt 갱신 일시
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
        this.count = count != null ? count : 0;
        this.updatedAt = updatedAt != null ? updatedAt : OffsetDateTime.now();
    }
}
