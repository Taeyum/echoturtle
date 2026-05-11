package kr.echoturtle.auth.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.UUID;
import kr.echoturtle.common.domain.BaseEntity;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Refresh Token Rotation 의 family 단위 집계 루트 Entity.
 *
 * <p>한 family 는 한 사용자의 한 디바이스 세션을 나타낸다.
 * family 단위로 revoke 하여 탈취 감지 시 전체 무효화를 보장한다.</p>
 *
 * <p>BaseEntity 를 상속하여 {@code created_at} / {@code updated_at} 을 JPA Auditing 으로 관리한다.</p>
 *
 * @since 2026-05-10
 */
@Entity
@Table(name = "refresh_token_families", schema = "auth")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RefreshTokenFamily extends BaseEntity {

    /**
     * Family 고유 식별자 (UUIDv7 — 애플리케이션 채번).
     */
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    /**
     * family 소유자 사용자 ID (opaque UUID reference).
     */
    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    /**
     * 클라이언트 디바이스 지문 (선택, 최대 128자).
     */
    @Column(name = "device_fingerprint", length = 128)
    private String deviceFingerprint;

    /**
     * 최근 rotation 시각.
     */
    @Column(name = "last_rotated_at", nullable = false)
    private OffsetDateTime lastRotatedAt;

    /**
     * family revoke 시각 (null 이면 유효).
     */
    @Column(name = "revoked_at")
    private OffsetDateTime revokedAt;

    /**
     * 새 RefreshTokenFamily 를 생성한다.
     *
     * @param id                family 고유 식별자
     * @param userId            소유자 사용자 ID
     * @param deviceFingerprint 디바이스 지문 (null 허용)
     * @return 생성된 {@link RefreshTokenFamily} 인스턴스
     */
    public static RefreshTokenFamily create(
            final UUID id,
            final UUID userId,
            final String deviceFingerprint
    ) {
        final RefreshTokenFamily family = new RefreshTokenFamily();
        family.id = id;
        family.userId = userId;
        family.deviceFingerprint = deviceFingerprint;
        family.lastRotatedAt = OffsetDateTime.now();
        return family;
    }

    /**
     * family 를 revoke 처리한다.
     *
     * @param revokedAt revoke 시각
     */
    public void revoke(final OffsetDateTime revokedAt) {
        this.revokedAt = revokedAt;
    }

    /**
     * family 가 유효한지 확인한다.
     *
     * @return revoked_at 이 null 이면 {@code true}
     */
    public boolean isActive() {
        return this.revokedAt == null;
    }

    /**
     * rotation 시각을 갱신한다.
     *
     * @param rotatedAt 갱신 시각
     */
    public void updateLastRotatedAt(final OffsetDateTime rotatedAt) {
        this.lastRotatedAt = rotatedAt;
    }
}
