package kr.echoturtle.engagement.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.OffsetDateTime;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * 사용자별 거북이 통계 엔티티.
 *
 * <p>{@code engagement.turtle_stats} 테이블에 매핑된다. PK 는 {@code user_id}.</p>
 * <p>{@code @Version}으로 동시 업데이트 충돌을 이중 보호한다.
 * 경험치 적립 시 {@code TurtleStatsRepository#findByIdForUpdate}의 Pessimistic Lock 이 선행하므로
 * Optimistic Lock 충돌은 드물게만 발생한다.</p>
 *
 * @since 2026-05-11
 */
@Entity
@Table(name = "turtle_stats", schema = "engagement")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TurtleStats {

    @Id
    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "user_id", columnDefinition = "uuid")
    private UUID userId;

    @Column(nullable = false)
    private Integer level;

    @Column(nullable = false)
    private Integer exp;

    @Column(name = "total_pickups", nullable = false)
    private Integer totalPickups;

    @Column(name = "total_points", nullable = false)
    private Integer totalPoints;

    @Version
    @Column(name = "version")
    private Long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    /**
     * 신규 거북이 통계 생성 빌더 생성자.
     *
     * @param userId 사용자 ID (PK)
     * @since 2026-05-11
     */
    @Builder
    private TurtleStats(final UUID userId) {
        this.userId = userId;
        this.level = 1;
        this.exp = 0;
        this.totalPickups = 0;
        this.totalPoints = 0;
        this.version = null;
        this.createdAt = OffsetDateTime.now();
        this.updatedAt = this.createdAt;
    }

    /**
     * 점수를 누적하고 레벨업 정책을 적용한다.
     *
     * <p>레벨업 정책: {@code exp >= level * 100} 일 때 레벨업하고 초과분을 다음 레벨 exp 로 이월한다.</p>
     *
     * @param points 누적할 점수 (0 이하이면 무시)
     * @since 2026-05-11
     */
    public void addPoints(final int points) {
        if (points <= 0) {
            return;
        }
        this.totalPoints += points;
        this.exp += points;
        while (this.exp >= this.level * 100) {
            this.exp -= this.level * 100;
            this.level++;
        }
    }

    /**
     * 수거 횟수를 1 증가시킨다.
     *
     * @since 2026-05-11
     */
    public void incrementPickup() {
        this.totalPickups++;
    }

    /**
     * JPA update 시 updated_at 을 갱신한다.
     *
     * @since 2026-05-11
     */
    @PreUpdate
    void preUpdate() {
        this.updatedAt = OffsetDateTime.now();
    }
}
