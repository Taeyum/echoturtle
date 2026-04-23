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
 * 주간 랭킹 스냅샷 엔티티.
 *
 * <p>{@code engagement_ranking_weekly_snapshot} 테이블에 매핑된다.</p>
 * <p>(week_start, user_id) 복합 PK — cross-cutting 스케줄러가 매주 갱신한다.</p>
 *
 * @since 2026-04-23
 */
@Entity
@Table(
    name = "engagement_ranking_weekly_snapshot",
    indexes = @Index(name = "ranking_weekly_points_idx", columnList = "week_start, points DESC")
)
@IdClass(RankingWeeklySnapshotId.class)
@Getter
@NoArgsConstructor(access = lombok.AccessLevel.PROTECTED)
public class RankingWeeklySnapshot {

    @Id
    @Column(name = "week_start", nullable = false)
    private LocalDate weekStart;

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
     * 주간 랭킹 스냅샷 생성 빌더 생성자.
     *
     * @param weekStart 주간 시작일 (월요일)
     * @param userId    사용자 ID
     * @param rank      이번 주 순위
     * @param points    이번 주 점수
     * @since 2026-04-23
     */
    @Builder
    private RankingWeeklySnapshot(
            final LocalDate weekStart,
            final UUID userId,
            final Integer rank,
            final Integer points) {
        this.weekStart = weekStart;
        this.userId = userId;
        this.rank = rank;
        this.points = points;
        this.createdAt = OffsetDateTime.now();
    }
}
