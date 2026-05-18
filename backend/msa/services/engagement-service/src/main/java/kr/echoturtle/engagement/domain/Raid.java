package kr.echoturtle.engagement.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * 레이드 Aggregate Root.
 *
 * <p>{@code engagement.raids} 테이블에 매핑된다.</p>
 * <p>BR-RAID-007: actorStateAtCreation 기반 보상 판정의 컨텍스트를 제공한다.</p>
 *
 * <p>상태 전이:</p>
 * <ul>
 *   <li>{@link #activate} — SCHEDULED → ACTIVE</li>
 *   <li>{@link #complete} — ACTIVE → COMPLETED</li>
 *   <li>{@link #cancel} — SCHEDULED|ACTIVE → CANCELLED</li>
 * </ul>
 *
 * @since 2026-05-11
 */
@Entity
@Table(
    name = "raids",
    schema = "engagement",
    indexes = {
        @Index(name = "raids_status_start_idx", columnList = "status, start_at DESC"),
        @Index(name = "raids_type_status_idx",  columnList = "raid_type, status, start_at")
    }
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Raid {

    private static final long CHAT_GRACE_HOURS_AFTER_COMPLETION = 6L;

    @Id
    @JdbcTypeCode(SqlTypes.UUID)
    @Column(columnDefinition = "uuid")
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(name = "raid_type", nullable = false, length = 16)
    private RaidType raidType;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "creator_id", columnDefinition = "uuid")
    private UUID creatorId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private RaidStatus status;

    @Column(nullable = false, length = 120)
    private String title;

    @Column(columnDefinition = "text")
    private String description;

    @Column(name = "location_name", length = 120)
    private String locationName;

    @Column(name = "location_lat")
    private Double locationLat;

    @Column(name = "location_lng")
    private Double locationLng;

    @Column(nullable = false)
    private Integer capacity;

    @Column(name = "scheduled_at", nullable = false)
    private OffsetDateTime scheduledAt;

    @Column(name = "start_at")
    private OffsetDateTime startAt;

    @Column(name = "end_at")
    private OffsetDateTime endAt;

    @Column(name = "cancelled_at")
    private OffsetDateTime cancelledAt;

    @Column(name = "active_qr_token_hash", length = 64)
    private String activeQrTokenHash;

    @Column(name = "active_qr_issued_at")
    private OffsetDateTime activeQrIssuedAt;

    @Column(name = "active_qr_expires_at")
    private OffsetDateTime activeQrExpiresAt;

    @Column(name = "active_qr_url", length = 512)
    private String activeQrUrl;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    /**
     * 레이드 생성 빌더 생성자.
     *
     * @param id           UUIDv7 PK
     * @param raidType     레이드 유형
     * @param creatorId    생성자 ID (CITIZEN 레이드만 non-null)
     * @param status       초기 상태 (null 이면 {@link RaidStatus#SCHEDULED})
     * @param title        제목
     * @param description  설명
     * @param locationName 장소명
     * @param locationLat  위도
     * @param locationLng  경도
     * @param capacity     정원 (null 이면 30)
     * @param scheduledAt  예정 일시
     * @param endAt        종료 일시
     * @since 2026-05-11
     */
    @Builder
    private Raid(
            final UUID id,
            final RaidType raidType,
            final UUID creatorId,
            final RaidStatus status,
            final String title,
            final String description,
            final String locationName,
            final Double locationLat,
            final Double locationLng,
            final Integer capacity,
            final OffsetDateTime scheduledAt,
            final OffsetDateTime endAt) {
        this.id = id;
        this.raidType = raidType;
        this.creatorId = creatorId;
        this.status = status != null ? status : RaidStatus.SCHEDULED;
        this.title = title;
        this.description = description;
        this.locationName = locationName;
        this.locationLat = locationLat;
        this.locationLng = locationLng;
        this.capacity = capacity != null ? capacity : 30;
        this.scheduledAt = scheduledAt;
        this.endAt = endAt;
        this.createdAt = OffsetDateTime.now();
        this.updatedAt = this.createdAt;
    }

    /**
     * SCHEDULED → ACTIVE 상태로 전이한다.
     *
     * @param startAt 실제 시작 일시
     * @throws IllegalStateException 현재 상태가 SCHEDULED 가 아닌 경우 (ENG_002)
     * @since 2026-05-11
     */
    public void activate(final OffsetDateTime startAt) {
        if (this.status != RaidStatus.SCHEDULED) {
            throw new IllegalStateException("ENG_002");
        }
        this.status = RaidStatus.ACTIVE;
        this.startAt = startAt;
    }

    /**
     * ACTIVE → COMPLETED 상태로 전이한다.
     *
     * @param endAt 종료 일시
     * @throws IllegalStateException 현재 상태가 ACTIVE 가 아닌 경우 (ENG_002)
     * @since 2026-05-11
     */
    public void complete(final OffsetDateTime endAt) {
        if (this.status != RaidStatus.ACTIVE) {
            throw new IllegalStateException("ENG_002");
        }
        this.status = RaidStatus.COMPLETED;
        this.endAt = endAt;
    }

    /**
     * SCHEDULED 또는 ACTIVE → CANCELLED 상태로 전이한다.
     *
     * @param cancelledAt 취소 일시
     * @throws IllegalStateException 이미 완료되었거나 취소된 경우 (ENG_002)
     * @since 2026-05-11
     */
    public void cancel(final OffsetDateTime cancelledAt) {
        if (this.status == RaidStatus.COMPLETED || this.status == RaidStatus.CANCELLED) {
            throw new IllegalStateException("ENG_002");
        }
        this.status = RaidStatus.CANCELLED;
        this.cancelledAt = cancelledAt;
        this.clearActiveQrToken();
    }

    /**
     * ACTIVE 상태의 현재 QR 토큰을 발급하거나 교체한다.
     *
     * <p>기존 QR 세션이 있으면 즉시 무효화하고 새 값으로 교체한다 (재발급 포함).</p>
     *
     * @param tokenHash 새 QR 토큰 hash
     * @param hostQrUrl QR 코드에 인코딩할 URL payload
     * @param issuedAt  발급 시각
     * @param expiresAt 만료 시각
     * @throws IllegalStateException    현재 상태가 ACTIVE 가 아닌 경우 (ENG_009)
     * @throws IllegalArgumentException 토큰 hash 가 비었거나 만료 시각이 발급 시각 이후가 아닌 경우
     * @since 2026-05-11
     */
    public void issueActiveQrTokenHash(
            final String tokenHash,
            final String hostQrUrl,
            final OffsetDateTime issuedAt,
            final OffsetDateTime expiresAt) {
        if (this.status != RaidStatus.ACTIVE) {
            throw new IllegalStateException("ENG_009");
        }
        if (tokenHash == null || tokenHash.isBlank()) {
            throw new IllegalArgumentException("tokenHash must not be blank");
        }
        if (issuedAt == null || expiresAt == null || !expiresAt.isAfter(issuedAt)) {
            throw new IllegalArgumentException("expiresAt must be after issuedAt");
        }
        this.activeQrTokenHash = tokenHash;
        this.activeQrUrl = hostQrUrl;
        this.activeQrIssuedAt = issuedAt;
        this.activeQrExpiresAt = expiresAt;
    }

    /**
     * 현재 활성 QR 토큰을 무효화한다.
     *
     * @since 2026-05-11
     */
    public void clearActiveQrToken() {
        this.activeQrTokenHash = null;
        this.activeQrUrl = null;
        this.activeQrIssuedAt = null;
        this.activeQrExpiresAt = null;
    }

    /**
     * 현재 사용할 수 있는 활성 QR 세션인지 확인한다.
     *
     * @param now 검증 기준 시각
     * @return ACTIVE 상태이고 QR hash 와 만료 시각이 존재하며 아직 만료되지 않았으면 true
     * @since 2026-05-11
     */
    public boolean hasUsableActiveQrSessionAt(final OffsetDateTime now) {
        return this.status == RaidStatus.ACTIVE
                && this.activeQrTokenHash != null
                && this.activeQrExpiresAt != null
                && now != null
                && now.isBefore(this.activeQrExpiresAt);
    }

    /**
     * 지정 시각에 레이드를 시작할 수 있는지 확인한다.
     *
     * @param now 검증 기준 시각
     * @return 예정 시각 30분 전 이후이면 true
     * @since 2026-05-11
     */
    public boolean canActivateAt(final OffsetDateTime now) {
        return !now.isBefore(this.scheduledAt.minusMinutes(30));
    }

    /**
     * 지정 시각에 레이드 참여 또는 레이드 자체를 취소할 수 있는지 확인한다.
     *
     * @param now 검증 기준 시각
     * @return 예정 시각 3시간 전이면 true
     * @since 2026-05-11
     */
    public boolean canCancelAt(final OffsetDateTime now) {
        return now.isBefore(this.scheduledAt.minusHours(3));
    }

    /**
     * 예정 시각이 지났지만 아직 시작되지 않은 레이드인지 확인한다.
     *
     * @param now 검증 기준 시각
     * @return SCHEDULED 상태이고 예정 시각이 지났으면 true
     * @since 2026-05-11
     */
    public boolean isDelayedAt(final OffsetDateTime now) {
        return this.status == RaidStatus.SCHEDULED && now.isAfter(this.scheduledAt);
    }

    /**
     * 종료 시각이 지난 미완료 레이드인지 확인한다.
     *
     * @param now 검증 기준 시각
     * @return 종료 시각이 지났고 COMPLETED/CANCELLED 가 아니면 true
     * @since 2026-05-11
     */
    public boolean isExpiredAt(final OffsetDateTime now) {
        return this.endAt != null
                && !now.isBefore(this.endAt)
                && this.status != RaidStatus.COMPLETED
                && this.status != RaidStatus.CANCELLED;
    }

    /**
     * 지정 시각에 레이드 채팅이 가능한지 확인한다.
     *
     * <p>SCHEDULED/ACTIVE 상태이거나, COMPLETED 후 6시간 이내이면 채팅을 허용한다.</p>
     *
     * @param now 검증 기준 시각
     * @return 채팅 가능하면 true
     * @since 2026-05-11
     */
    public boolean canChatAt(final OffsetDateTime now) {
        if (now == null) {
            return false;
        }
        if (this.status == RaidStatus.SCHEDULED || this.status == RaidStatus.ACTIVE) {
            return true;
        }
        return this.status == RaidStatus.COMPLETED
                && this.endAt != null
                && !now.isAfter(this.endAt.plusHours(CHAT_GRACE_HOURS_AFTER_COMPLETION));
    }

    /**
     * 시민 레이드 정보를 수정한다 — {@link RaidType#CITIZEN} 한정.
     *
     * <p>null 파라미터는 변경하지 않는다 (Partial Update).</p>
     *
     * @param title        새 제목 (null 이면 변경 없음)
     * @param description  새 설명 (null 이면 변경 없음)
     * @param locationName 새 장소명 (null 이면 변경 없음)
     * @param locationLat  새 위도 (null 이면 변경 없음)
     * @param locationLng  새 경도 (null 이면 변경 없음)
     * @param capacity     새 정원 (null 이면 변경 없음)
     * @param scheduledAt  새 예정 일시 (null 이면 변경 없음)
     * @param endAt        새 종료 일시 (null 이면 변경 없음)
     * @throws IllegalStateException 레이드 유형이 CITIZEN 이 아닌 경우 (ENG_003)
     * @since 2026-05-11
     */
    public void updateCitizenInfo(
            final String title,
            final String description,
            final String locationName,
            final Double locationLat,
            final Double locationLng,
            final Integer capacity,
            final OffsetDateTime scheduledAt,
            final OffsetDateTime endAt) {
        if (this.raidType != RaidType.CITIZEN) {
            throw new IllegalStateException("ENG_003");
        }
        if (title != null) {
            this.title = title;
        }
        if (description != null) {
            this.description = description;
        }
        if (locationName != null) {
            this.locationName = locationName;
        }
        if (locationLat != null) {
            this.locationLat = locationLat;
        }
        if (locationLng != null) {
            this.locationLng = locationLng;
        }
        if (capacity != null) {
            this.capacity = capacity;
        }
        if (scheduledAt != null) {
            this.scheduledAt = scheduledAt;
        }
        if (endAt != null) {
            this.endAt = endAt;
        }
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
