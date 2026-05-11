package kr.echoturtle.engagement.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PreUpdate;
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
 * 참여 Aggregate Root.
 *
 * <p>{@code engagement.engagement_participation} 테이블에 매핑된다.</p>
 * <p>UNIQUE(raid_id, user_id) DB 제약으로 중복 참여를 구조적으로 차단한다.</p>
 * <p>{@code actorStateAtCreation}은 참여 시점의 계정 상태를 영구 보존한다 (BR-RAID-007 기준).</p>
 *
 * @since 2026-05-11
 */
@Entity
@Table(
    name = "engagement_participation",
    schema = "engagement",
    uniqueConstraints = @UniqueConstraint(
        name = "participation_unique",
        columnNames = {"raid_id", "user_id"}
    ),
    indexes = {
        @Index(name = "participation_user_applied_idx", columnList = "user_id, applied_at DESC"),
        @Index(name = "participation_raid_status_idx",  columnList = "raid_id, status")
    }
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class EngagementParticipation {

    @Id
    @JdbcTypeCode(SqlTypes.UUID)
    @Column(columnDefinition = "uuid")
    private UUID id;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "raid_id", nullable = false, columnDefinition = "uuid")
    private UUID raidId;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "user_id", nullable = false, columnDefinition = "uuid")
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "actor_state_at_creation", nullable = false, length = 16, updatable = false)
    private ActorState actorStateAtCreation;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private ParticipationStatus status;

    @Column(name = "qr_token_used", length = 255)
    private String qrTokenUsed;

    @Column(name = "applied_at", nullable = false)
    private OffsetDateTime appliedAt;

    @Column(name = "verified_at")
    private OffsetDateTime verifiedAt;

    @Column(name = "completed_at")
    private OffsetDateTime completedAt;

    @Column(name = "cancelled_at")
    private OffsetDateTime cancelledAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    /**
     * 참여 생성 빌더 생성자.
     *
     * @param id                   UUIDv7 PK
     * @param raidId               참여할 레이드 ID
     * @param userId               참여 사용자 ID
     * @param actorStateAtCreation 참여 시점의 계정 상태 (영구 보존)
     * @since 2026-05-11
     */
    @Builder
    private EngagementParticipation(
            final UUID id,
            final UUID raidId,
            final UUID userId,
            final ActorState actorStateAtCreation) {
        this.id = id;
        this.raidId = raidId;
        this.userId = userId;
        this.actorStateAtCreation = actorStateAtCreation;
        this.status = ParticipationStatus.APPLIED;
        this.appliedAt = OffsetDateTime.now();
        this.createdAt = this.appliedAt;
        this.updatedAt = this.appliedAt;
    }

    /**
     * QR 토큰 인증 완료 처리를 수행한다 — APPLIED → VERIFIED 전이.
     *
     * <p>{@code qr_token_used}에는 raw QR 토큰이 아니라 해시를 저장한다.</p>
     *
     * @param qrToken    사용된 QR 토큰 해시
     * @param verifiedAt QR 인증 완료 일시
     * @throws IllegalStateException 현재 상태가 APPLIED 가 아닌 경우 (ENG_007)
     * @since 2026-05-11
     */
    public void markVerified(final String qrToken, final OffsetDateTime verifiedAt) {
        if (this.status != ParticipationStatus.APPLIED) {
            throw new IllegalStateException("ENG_007");
        }
        this.qrTokenUsed = qrToken;
        this.verifiedAt = verifiedAt;
        this.status = ParticipationStatus.VERIFIED;
    }

    /**
     * 레이드 완료 정산 시 호출된다 — VERIFIED → COMPLETED 전이.
     *
     * @param completedAt 정산 완료 일시
     * @throws IllegalStateException 현재 상태가 VERIFIED 가 아닌 경우 (ENG_009)
     * @since 2026-05-11
     */
    public void markCompleted(final OffsetDateTime completedAt) {
        if (this.status != ParticipationStatus.VERIFIED) {
            throw new IllegalStateException("ENG_009");
        }
        this.completedAt = completedAt;
        this.status = ParticipationStatus.COMPLETED;
    }

    /**
     * 참여를 취소 처리한다 — APPLIED|VERIFIED → CANCELLED 전이.
     *
     * @param cancelledAt 취소 일시
     * @throws IllegalStateException 이미 완료되었거나 취소된 경우 (ENG_006)
     * @since 2026-05-11
     */
    public void cancel(final OffsetDateTime cancelledAt) {
        if (this.status == ParticipationStatus.COMPLETED || this.status == ParticipationStatus.CANCELLED) {
            throw new IllegalStateException("ENG_006");
        }
        this.cancelledAt = cancelledAt;
        this.status = ParticipationStatus.CANCELLED;
    }

    /**
     * 취소된 참여를 다시 신청 상태로 되돌린다.
     *
     * @throws IllegalStateException 현재 상태가 CANCELLED 가 아닌 경우 (ENG_PART_001)
     * @since 2026-05-11
     */
    public void reapply() {
        if (this.status != ParticipationStatus.CANCELLED) {
            throw new IllegalStateException("ENG_PART_001");
        }
        this.status = ParticipationStatus.APPLIED;
        this.appliedAt = OffsetDateTime.now();
        this.cancelledAt = null;
        this.verifiedAt = null;
        this.completedAt = null;
        this.qrTokenUsed = null;
    }

    /**
     * 현재 참여가 활성 상태(APPLIED 또는 VERIFIED)인지 확인한다.
     *
     * @return APPLIED 또는 VERIFIED 이면 true
     * @since 2026-05-11
     */
    public boolean isActive() {
        return this.status == ParticipationStatus.APPLIED
                || this.status == ParticipationStatus.VERIFIED;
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
