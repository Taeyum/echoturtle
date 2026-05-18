package kr.echoturtle.engagement.domain;

import java.io.Serializable;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * {@link CumulativeRankingSnapshot} 복합 PK 클래스.
 *
 * <p>{@code @IdClass} 패턴으로 {@code (snapshot_at, user_id)} 복합 PK 를 표현한다.
 * {@link Serializable} 구현과 {@code equals}/{@code hashCode} 재정의가 필수이다.</p>
 *
 * @since 2026-05-17
 */
public final class CumulativeRankingSnapshotId implements Serializable {

    private Instant snapshotAt;
    private UUID userId;

    /** JPA 스펙 요구 기본 생성자. */
    public CumulativeRankingSnapshotId() {
    }

    /**
     * 복합 PK 인스턴스를 생성한다.
     *
     * @param snapshotAt 스냅샷 시각
     * @param userId     사용자 ID
     * @since 2026-05-17
     */
    public CumulativeRankingSnapshotId(final Instant snapshotAt, final UUID userId) {
        this.snapshotAt = snapshotAt;
        this.userId = userId;
    }

    @Override
    public boolean equals(final Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof CumulativeRankingSnapshotId that)) {
            return false;
        }
        return Objects.equals(this.snapshotAt, that.snapshotAt)
                && Objects.equals(this.userId, that.userId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(this.snapshotAt, this.userId);
    }
}
