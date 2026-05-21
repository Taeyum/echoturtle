package kr.echoturtle.monolithicapp.engagement.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * 사용자 활동 로그 엔티티.
 *
 * <p>{@code engagement_activity_log} 테이블에 매핑된다.</p>
 * <p>{@code id}는 UUIDv7 — 시간 순서 보존으로 cursor 페이지네이션({@code id DESC})의 source로 활용한다.</p>
 *
 * @since 2026-04-23
 */
@Entity
@Table(
    name = "engagement_activity_log",
    indexes = @Index(name = "activity_log_user_id_desc_idx", columnList = "user_id, id DESC")
)
@Getter
@NoArgsConstructor(access = lombok.AccessLevel.PROTECTED)
public class ActivityLog {

    @Id
    @JdbcTypeCode(SqlTypes.UUID)
    @Column(columnDefinition = "uuid")
    private UUID id;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "user_id", nullable = false, columnDefinition = "uuid")
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "activity_type", nullable = false, length = 40)
    private ActivityType activityType;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "ref_id", columnDefinition = "uuid")
    private UUID refId;

    @Column(name = "earned_points", nullable = false)
    private Integer earnedPoints;

    @Column(name = "point_policy_version", length = 20)
    private String pointPolicyVersion;

    @Column(length = 255)
    private String description;

    @Column(name = "dedup_key", length = 255)
    private String dedupKey;

    @Column(name = "occurred_at", nullable = false)
    private OffsetDateTime occurredAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    /**
     * 활동 로그 생성 빌더 생성자.
     *
     * @param id                 UUIDv7 PK
     * @param userId             사용자 ID
     * @param activityType       활동 유형
     * @param refId              참조 도메인 객체 ID (nullable)
     * @param earnedPoints       획득 포인트 (null 이면 0)
     * @param pointPolicyVersion 포인트 정책 버전
     * @param description        활동 설명
     * @param dedupKey           중복 지급 방지 키
     * @param occurredAt         활동 발생 일시 (null 이면 현재 시각)
     * @since 2026-04-23
     */
    @Builder
    private ActivityLog(
            final UUID id,
            final UUID userId,
            final ActivityType activityType,
            final UUID refId,
            final Integer earnedPoints,
            final String pointPolicyVersion,
            final String description,
            final String dedupKey,
            final OffsetDateTime occurredAt) {
        this.id = id;
        this.userId = userId;
        this.activityType = activityType;
        this.refId = refId;
        this.earnedPoints = earnedPoints != null ? earnedPoints : 0;
        this.pointPolicyVersion = pointPolicyVersion;
        this.description = description;
        this.dedupKey = dedupKey;
        this.occurredAt = occurredAt != null ? occurredAt : OffsetDateTime.now();
        this.createdAt = OffsetDateTime.now();
    }
}
