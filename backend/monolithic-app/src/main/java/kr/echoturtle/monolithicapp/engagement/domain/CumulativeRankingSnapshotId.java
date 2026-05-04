package kr.echoturtle.monolithicapp.engagement.domain;

import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/**
 * {@link CumulativeRankingSnapshot}의 복합 PK 클래스.
 *
 * <p>JPA {@code @IdClass} 요구사항: {@code Serializable} 구현, {@code equals/hashCode} 재정의, 기본 생성자 필수.</p>
 *
 * @since 2026-04-23
 */
@NoArgsConstructor
public class CumulativeRankingSnapshotId implements Serializable {

    private LocalDate snapshotDate;
    private UUID userId;

    /**
     * 복합 PK 생성자.
     *
     * @param snapshotDate 스냅샷 기준일
     * @param userId    사용자 ID
     * @since 2026-04-23
     */
    public CumulativeRankingSnapshotId(final LocalDate snapshotDate, final UUID userId) {
        this.snapshotDate = snapshotDate;
        this.userId = userId;
    }

    @Override
    public boolean equals(final Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof CumulativeRankingSnapshotId other)) {
            return false;
        }
        return Objects.equals(this.snapshotDate, other.snapshotDate)
            && Objects.equals(this.userId, other.userId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(this.snapshotDate, this.userId);
    }
}
