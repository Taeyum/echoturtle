package kr.echoturtle.auth.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.UUID;
import kr.echoturtle.common.domain.BaseEntity;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 개별 Refresh Token 레코드 Entity.
 *
 * <p>한 RefreshToken 은 한 {@link RefreshTokenFamily} 에 속하며,
 * rotation 시마다 신규 레코드를 생성하고 이전 레코드는 {@code rotated_to} 체인으로 연결된다.</p>
 *
 * <p>cross-domain JPA association 금지 원칙에 따라 다른 서비스 소유 테이블의 FK 는 사용하지 않는다.</p>
 *
 * @since 2026-05-10
 */
@Entity
@Table(name = "refresh_tokens", schema = "auth")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RefreshToken extends BaseEntity {

    /**
     * JWT ID (jti 클레임) — 토큰 고유 식별자.
     */
    @Id
    @Column(name = "jti", nullable = false, updatable = false)
    private UUID jti;

    /**
     * 소속 family.
     */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "family_id", nullable = false, updatable = false)
    private RefreshTokenFamily family;

    /**
     * 페어 Access Token 의 jti (선택).
     */
    @Column(name = "at_jti")
    private UUID atJti;

    /**
     * 발급 시각.
     */
    @Column(name = "issued_at", nullable = false, updatable = false)
    private OffsetDateTime issuedAt;

    /**
     * 만료 시각.
     */
    @Column(name = "expires_at", nullable = false, updatable = false)
    private OffsetDateTime expiresAt;

    /**
     * rotation 후 새 jti (rotation 완료 시 설정).
     */
    @Column(name = "rotated_to")
    private UUID rotatedTo;

    /**
     * revoke 시각 (null 이면 유효).
     */
    @Column(name = "revoked_at")
    private OffsetDateTime revokedAt;

    /**
     * 새 RefreshToken 레코드를 생성한다.
     *
     * @param jti       JWT ID
     * @param family    소속 family
     * @param expiresAt 만료 시각
     * @return 생성된 {@link RefreshToken} 인스턴스
     */
    public static RefreshToken create(
            final UUID jti,
            final RefreshTokenFamily family,
            final OffsetDateTime expiresAt
    ) {
        final RefreshToken token = new RefreshToken();
        token.jti = jti;
        token.family = family;
        token.issuedAt = OffsetDateTime.now();
        token.expiresAt = expiresAt;
        return token;
    }

    /**
     * 토큰을 rotation 처리한다.
     *
     * @param newJti rotation 으로 생성된 새 jti
     */
    public void rotate(final UUID newJti) {
        this.rotatedTo = newJti;
    }

    /**
     * 토큰을 즉시 revoke 처리한다.
     *
     * @param revokedAt revoke 시각
     */
    public void revoke(final OffsetDateTime revokedAt) {
        this.revokedAt = revokedAt;
    }

    /**
     * 토큰이 유효한지 확인한다.
     *
     * @return revoked_at 이 null 이고 expires_at 이 현재 이후이면 {@code true}
     */
    public boolean isValid() {
        return this.revokedAt == null && this.expiresAt.isAfter(OffsetDateTime.now());
    }
}
