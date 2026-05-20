package kr.echoturtle.engagement.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * 사용자 활동 로그 엔티티 — 마이페이지 '최근 활동' 의 SoR.
 *
 * <p>{@code engagement.activity_log} 테이블에 매핑된다. {@code id} 는 UUIDv7 로
 * 발급되어 시간 순 정렬을 보장하며 cursor pagination ({@code id DESC}) 의 source 로
 * 사용된다.</p>
 *
 * <p>{@code dedup_key} 는 partial unique index 가 걸려 있어 NOT NULL 인 경우 중복 적재를
 * 구조적으로 차단한다. 적재 시점에 동일 dedup_key 가 이미 존재하면 JPA save 가
 * {@link org.springframework.dao.DataIntegrityViolationException} 으로 실패하므로
 * application 계층이 silent skip 처리하여 멱등성을 보장한다.</p>
 *
 * @since 2026-05-19
 */
@Entity
@Table(name = "activity_log", schema = "engagement")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ActivityLog {

    @Id
    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "id", nullable = false, updatable = false, columnDefinition = "uuid")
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

    @Column(name = "description", length = 255)
    private String description;

    @Column(name = "dedup_key", length = 255)
    private String dedupKey;

    @Column(name = "occurred_at", nullable = false)
    private OffsetDateTime occurredAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    /**
     * 활동 로그 생성 빌더.
     *
     * <p>{@code earnedPoints} 가 null 이면 0 으로, {@code occurredAt} 이 null 이면
     * 현재 시각으로 보정한다. {@code createdAt} 은 항상 현재 시각으로 설정된다.</p>
     *
     * @param id                 UUIDv7 PK
     * @param userId             사용자 ID
     * @param activityType       활동 유형
     * @param refId              참조 도메인 객체 ID (nullable)
     * @param earnedPoints       획득 포인트 (null → 0)
     * @param pointPolicyVersion 포인트 정책 버전
     * @param description        활동 설명
     * @param dedupKey           멱등성 키 (NOT NULL 이면 전역 UNIQUE, null 허용 시 중복 허용)
     * @param occurredAt         활동 발생 일시 (null → 현재 시각)
     * @since 2026-05-19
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
            final OffsetDateTime occurredAt
    ) {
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
