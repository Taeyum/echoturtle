package kr.echoturtle.notification.domain;

import jakarta.persistence.Access;
import jakarta.persistence.AccessType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.UUID;

/**
 * Web Push 구독 엔티티.
 *
 * <p>브라우저 PushSubscription (RFC 8030 endpoint + RFC 8291 키쌍) 을 보관한다.
 * endpoint 는 UNIQUE 하며, soft delete ({@code disabledAt}) 정책을 사용한다.
 * endpoint / p256dh / auth 는 capability credential 이므로 로그·메트릭에 원문을 노출하지 않는다.</p>
 *
 * <p>MSA 분리 원칙에 따라 users 테이블에 대한 FK 를 갖지 않는다.
 * 사용자 탈퇴 연동은 user.deleted Kafka 이벤트 consumer / nightly cleanup 으로 처리한다.</p>
 *
 * @since 2026-05-17
 */
@Entity
@Table(name = "notification_push_subscriptions", schema = "notification_core")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Access(AccessType.FIELD)
public class PushSubscription {

    @Id
    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "id", columnDefinition = "uuid")
    private UUID id;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "user_id", columnDefinition = "uuid", nullable = false)
    private UUID userId;

    @Column(name = "endpoint", nullable = false)
    private String endpoint;

    @Column(name = "p256dh", nullable = false)
    private String p256dh;

    @Column(name = "auth", nullable = false)
    private String auth;

    @Column(name = "expires_at")
    private OffsetDateTime expiresAt;

    @Column(name = "failure_count", nullable = false)
    private int failureCount;

    @Column(name = "last_failed_at")
    private OffsetDateTime lastFailedAt;

    @Column(name = "disabled_at")
    private OffsetDateTime disabledAt;

    @Version
    @Column(name = "version", nullable = false)
    private int version;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    /**
     * 신규 구독 엔티티를 생성한다.
     *
     * @param id        엔티티 ID (UUIDv7)
     * @param userId    구독 소유 사용자 ID
     * @param endpoint  브라우저 Push service endpoint URL
     * @param p256dh    구독 공개 키 (base64url)
     * @param auth      구독 인증 시크릿 (base64url)
     * @param expiresAt 만료 시각; 만료 정보 없으면 null
     * @param now       생성 기준 시각
     * @return 초기화된 PushSubscription 엔티티
     * @since 2026-05-17
     */
    public static PushSubscription create(
            final UUID id,
            final UUID userId,
            final String endpoint,
            final String p256dh,
            final String auth,
            final OffsetDateTime expiresAt,
            final OffsetDateTime now) {
        Objects.requireNonNull(id, "id must not be null");
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(endpoint, "endpoint must not be null");
        Objects.requireNonNull(p256dh, "p256dh must not be null");
        Objects.requireNonNull(auth, "auth must not be null");
        Objects.requireNonNull(now, "now must not be null");

        final PushSubscription entity = new PushSubscription();
        entity.id = id;
        entity.userId = userId;
        entity.endpoint = endpoint;
        entity.p256dh = p256dh;
        entity.auth = auth;
        entity.expiresAt = expiresAt;
        entity.failureCount = 0;
        entity.lastFailedAt = null;
        entity.disabledAt = null;
        entity.version = 0;
        entity.createdAt = now;
        entity.updatedAt = now;
        return entity;
    }

    /**
     * 구독을 소프트 삭제한다.
     *
     * <p>이미 비활성화된 구독에 대한 재호출은 멱등하게 무시한다.</p>
     *
     * @param now 비활성화 기준 시각
     * @since 2026-05-17
     */
    public void disable(final OffsetDateTime now) {
        Objects.requireNonNull(now, "now must not be null");
        if (this.disabledAt != null) {
            return;
        }
        this.disabledAt = now;
        this.updatedAt = now;
    }

    /**
     * 구독이 현재 활성 상태인지 반환한다.
     *
     * @return {@code disabledAt} 이 null 이면 true
     * @since 2026-05-17
     */
    public boolean isActive() {
        return this.disabledAt == null;
    }

    /**
     * 지정 사용자가 구독 소유자인지 반환한다.
     *
     * @param candidateUserId 소유 여부를 확인할 사용자 ID
     * @return 소유자이면 true
     * @since 2026-05-17
     */
    public boolean isOwnedBy(final UUID candidateUserId) {
        Objects.requireNonNull(candidateUserId, "candidateUserId must not be null");
        return this.userId.equals(candidateUserId);
    }

    /**
     * 구독이 만료되었는지 반환한다.
     *
     * @param now 기준 시각
     * @return expiresAt 이 존재하고 now 이전이면 true
     * @since 2026-05-17
     */
    public boolean isExpired(final Instant now) {
        Objects.requireNonNull(now, "now must not be null");
        return this.expiresAt != null && this.expiresAt.toInstant().isBefore(now);
    }
}
