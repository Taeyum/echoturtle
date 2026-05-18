package kr.echoturtle.user.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 게스트 자격 흡수 감사 Entity.
 *
 * <p>REGISTERED 사용자가 게스트 자격을 흡수한 이력을 기록한다.
 * (user_id, guest_user_id) 유니크 제약으로 idempotency를 보장한다.</p>
 *
 * @since 2026-05-19
 */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "user_guest_claims", schema = "user_core")
public class UserGuestClaim {

    /** UUIDv7 — 애플리케이션 발급. */
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    /** 자격을 흡수한 REGISTERED 사용자 ID. */
    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    /** 흡수된 게스트 사용자 ID. */
    @Column(name = "guest_user_id", nullable = false, updatable = false)
    private UUID guestUserId;

    /** 흡수 처리 시각. */
    @Column(name = "claimed_at", nullable = false, updatable = false)
    private OffsetDateTime claimedAt;

    /**
     * 새 게스트 자격 흡수 이력을 생성한다.
     *
     * @param id          UUIDv7 식별자
     * @param userId      자격을 흡수한 등록 사용자 ID
     * @param guestUserId 흡수된 게스트 사용자 ID
     * @return 새 {@link UserGuestClaim} 인스턴스
     */
    public static UserGuestClaim create(final UUID id, final UUID userId, final UUID guestUserId) {
        Objects.requireNonNull(id, "id must not be null");
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(guestUserId, "guestUserId must not be null");

        final UserGuestClaim claim = new UserGuestClaim();
        claim.id = id;
        claim.userId = userId;
        claim.guestUserId = guestUserId;
        claim.claimedAt = OffsetDateTime.now();
        return claim;
    }
}
