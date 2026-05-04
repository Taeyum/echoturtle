package kr.echoturtle.monolithicapp.engagement.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * 누적 랭킹 스냅샷 엔티티.
 *
 * <p>{@code engagement_cumulative_ranking_snapshot} 테이블에 매핑된다.</p>
 * <p>(snapshot_date, user_id) 복합 PK — cross-cutting 스케줄러가 매일 갱신한다.</p>
 *
 * @since 2026-04-23
 */
@Entity
@Table(
    name = "engagement_cumulative_ranking_snapshot",
    indexes = @Index(name = "cumulative_ranking_snapshot_points_idx", columnList = "snapshot_date, points DESC")
)
@IdClass(CumulativeRankingSnapshotId.class)
@Getter
@NoArgsConstructor(access = lombok.AccessLevel.PROTECTED)
public class CumulativeRankingSnapshot {

    @Id
    @Column(name = "snapshot_date", nullable = false)
    private LocalDate snapshotDate;

    @Id
    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "user_id", nullable = false, columnDefinition = "uuid")
    private UUID userId;

    @Column(nullable = false)
    private Integer rank;

    @Column(nullable = false)
    private Integer points;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    /**
     * 누적 랭킹 스냅샷 생성 빌더 생성자.
     *
     * @param snapshotDate 스냅샷 기준일
     * @param userId    사용자 ID
     * @param rank      누적 랭킹 순위
     * @param points    누적 포인트
     * @since 2026-04-23
     */
    @Builder
    private CumulativeRankingSnapshot(
            final LocalDate snapshotDate,
            final UUID userId,
            final Integer rank,
            final Integer points) {
        this.snapshotDate = snapshotDate;
        this.userId = userId;
        this.rank = rank;
        this.points = points;
        this.createdAt = OffsetDateTime.now();
    }
}
