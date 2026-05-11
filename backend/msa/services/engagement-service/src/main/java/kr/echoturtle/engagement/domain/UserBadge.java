package kr.echoturtle.engagement.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.OffsetDateTime;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * 사용자가 획득한 뱃지 엔티티.
 *
 * <p>{@code engagement.user_badges} 테이블에 매핑된다.</p>
 * <p>UNIQUE(user_id, badge_id) 제약으로 중복 수여를 차단한다.</p>
 * <p>{@code raidId}는 레이드 무관 뱃지(자동 수여)를 위해 NULL 허용한다.</p>
 *
 * @since 2026-05-11
 */
@Entity
@Table(
    name = "user_badges",
    schema = "engagement",
    uniqueConstraints = @UniqueConstraint(
        name = "user_badge_uk",
        columnNames = {"user_id", "badge_id"}
    ),
    indexes = @Index(name = "user_badge_user_idx", columnList = "user_id")
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UserBadge {

    @Id
    @JdbcTypeCode(SqlTypes.UUID)
    @Column(columnDefinition = "uuid")
    private UUID id;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "user_id", nullable = false, columnDefinition = "uuid")
    private UUID userId;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "badge_id", nullable = false, columnDefinition = "uuid")
    private UUID badgeId;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "raid_id", columnDefinition = "uuid")
    private UUID raidId;

    @Column(name = "awarded_at", nullable = false, updatable = false)
    private OffsetDateTime awardedAt;

    /**
     * 사용자 뱃지 수여 빌더 생성자.
     *
     * @param id      UUIDv7 PK
     * @param userId  수여 대상 사용자 ID
     * @param badgeId 수여할 뱃지 ID
     * @param raidId  연관 레이드 ID (레이드 무관 수여 시 null)
     * @since 2026-05-11
     */
    @Builder
    private UserBadge(final UUID id, final UUID userId, final UUID badgeId, final UUID raidId) {
        this.id = id;
        this.userId = userId;
        this.badgeId = badgeId;
        this.raidId = raidId;
        this.awardedAt = OffsetDateTime.now();
    }
}
