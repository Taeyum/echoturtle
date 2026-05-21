package kr.echoturtle.monolithicapp.engagement.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * 사용자가 획득한 뱃지 엔티티.
 *
 * <p>{@code engagement_user_badge} 테이블에 매핑된다.</p>
 * <p>UNIQUE(user_id, badge_id) 제약으로 중복 수여를 차단한다.</p>
 *
 * @since 2026-04-23
 */
@Entity
@Table(
    name = "engagement_user_badge",
    uniqueConstraints = @UniqueConstraint(
        name = "user_badge_uk",
        columnNames = {"user_id", "badge_id"}
    ),
    indexes = @Index(name = "user_badge_user_idx", columnList = "user_id")
)
@Getter
@NoArgsConstructor(access = lombok.AccessLevel.PROTECTED)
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

    @Column(name = "awarded_at", nullable = false, updatable = false)
    private OffsetDateTime awardedAt;

    /**
     * 사용자 뱃지 수여 빌더 생성자.
     *
     * @param id      UUIDv7 PK
     * @param userId  수여 대상 사용자 ID
     * @param badgeId 수여할 뱃지 ID
     * @since 2026-04-23
     */
    @Builder
    private UserBadge(final UUID id, final UUID userId, final UUID badgeId) {
        this.id = id;
        this.userId = userId;
        this.badgeId = badgeId;
        this.awardedAt = OffsetDateTime.now();
    }
}
