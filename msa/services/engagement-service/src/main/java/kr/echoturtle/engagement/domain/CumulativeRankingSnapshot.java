package kr.echoturtle.engagement.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * 누적 랭킹 스냅샷 엔티티.
 *
 * <p>{@code engagement.cumulative_ranking_snapshot} 테이블에 매핑된다.
 * 복합 PK {@code (snapshot_at, user_id)} 로 특정 시각의 사용자 랭킹 정보를 저장한다.</p>
 *
 * <p>스냅샷은 정기 배치 또는 외부 트리거로만 생성되며, 생성 이후 수정되지 않는다.
 * 쓰기 경로는 항상 배치 도구를 통해 수행한다.</p>
 *
 * @since 2026-05-17
 */
@Entity
@Table(name = "cumulative_ranking_snapshot", schema = "engagement")
@IdClass(CumulativeRankingSnapshotId.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CumulativeRankingSnapshot {

    @Id
    @Column(name = "snapshot_at", nullable = false, updatable = false,
            columnDefinition = "TIMESTAMPTZ")
    private Instant snapshotAt;

    @Id
    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "user_id", columnDefinition = "uuid", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "rank", nullable = false)
    private Integer rank;

    @Column(name = "score", nullable = false)
    private Integer score;

    @Column(name = "nickname", nullable = false, length = 64)
    private String nickname;

    /**
     * 누적 랭킹 스냅샷 빌더 생성자.
     *
     * @param snapshotAt 스냅샷 시각
     * @param userId     사용자 ID
     * @param rank       순위
     * @param score      점수
     * @param nickname   닉네임
     * @since 2026-05-17
     */
    @Builder
    private CumulativeRankingSnapshot(
            final Instant snapshotAt,
            final UUID userId,
            final Integer rank,
            final Integer score,
            final String nickname) {
        this.snapshotAt = snapshotAt;
        this.userId = userId;
        this.rank = rank != null ? rank : 0;
        this.score = score != null ? score : 0;
        this.nickname = nickname != null ? nickname : "";
    }
}
