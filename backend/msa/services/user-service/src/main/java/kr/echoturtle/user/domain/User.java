package kr.echoturtle.user.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import kr.echoturtle.common.domain.BaseEntity;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * User 도메인 Aggregate Root.
 *
 * <p>사용자의 계정 상태(GUEST → REGISTERED) 전이, PII 관리(익명화),
 * 마지막 활동 시각 갱신을 관리한다.
 * UUIDv7 PK는 애플리케이션 레이어에서 발급한다
 * ({@link kr.echoturtle.common.domain.UuidV7Generator}).
 * 동시 닉네임 수정 충돌을 {@code @Version} Optimistic Lock으로 방어한다.</p>
 *
 * <p>상태 전이 불변식 (DB {@code users_state_role_consistency} CHECK 준수):
 * <ul>
 *   <li>GUEST: role=NULL, guestId≠NULL, email=NULL, promotedAt=NULL, anonymizedAt=NULL</li>
 *   <li>REGISTERED(활성): role≠NULL, email≠NULL, promotedAt≠NULL, anonymizedAt=NULL</li>
 *   <li>REGISTERED(익명화): anonymizedAt≠NULL, email=NULL, nickname=NULL, profileImageUrl=NULL</li>
 * </ul>
 * </p>
 *
 * @since 2026-05-10
 */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "users", schema = "user_core")
public class User extends BaseEntity {

    /** UUIDv7 — 애플리케이션 발급. DB DEFAULT 없음. */
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    /** 계정 상태 (GUEST | REGISTERED). */
    @Enumerated(EnumType.STRING)
    @Column(name = "account_state", nullable = false, length = 16)
    private AccountState accountState;

    /**
     * 사용자 권한 — GUEST 상태에서는 NULL, REGISTERED 이후 USER 이상.
     * CHECK 제약으로 GUEST row의 null 허용을 강제한다.
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "role", length = 32)
    private UserRole role;

    /** GUEST 세션 식별자 — GUEST 상태에서 NOT NULL, REGISTERED 전환 후 NULL 가능. */
    @Column(name = "guest_id", columnDefinition = "uuid")
    private UUID guestId;

    /** REGISTERED 사용자 이메일. anonymize() 시 NULL. */
    @Column(name = "email", length = 255)
    private String email;

    /** 닉네임 — REGISTERED 이후 설정 가능. anonymize() 시 NULL. */
    @Column(name = "nickname", length = 64)
    private String nickname;

    /** 프로필 이미지 URL 또는 data URL. anonymize() 시 NULL. */
    @Column(name = "profile_image_url", columnDefinition = "text")
    private String profileImageUrl;

    /** GUEST → REGISTERED 전환 시각. REGISTERED 상태에서 NOT NULL. */
    @Column(name = "promoted_at")
    private Instant promotedAt;

    /** 소프트 삭제(익명화) 시각. NULL이면 활성 사용자. */
    @Column(name = "anonymized_at")
    private Instant anonymizedAt;

    /** 마지막 활동 시각 — touch() 로 갱신. */
    @Column(name = "last_active_at", nullable = false)
    private Instant lastActiveAt;

    /** 게스트 쿠키 흡수 감사 시각. */
    @Column(name = "claimed_at")
    private Instant claimedAt;

    /** Optimistic Lock — 동시 닉네임 수정 충돌 방어. */
    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    /**
     * 신규 GUEST 사용자를 생성한다.
     *
     * <p>DB CHECK 제약 GUEST 분기:
     * role=NULL, guestId≠NULL, email=NULL, promotedAt=NULL, anonymizedAt=NULL.</p>
     *
     * @param id      UUIDv7 식별자 (애플리케이션 발급)
     * @param guestId 게스트 세션 식별자 (UUIDv7)
     * @return 새 GUEST 상태 {@link User} 인스턴스
     */
    public static User newGuest(final UUID id, final UUID guestId) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(guestId, "guestId");
        final User u = new User();
        u.id = id;
        u.accountState = AccountState.GUEST;
        u.role = null;
        u.guestId = guestId;
        u.lastActiveAt = Instant.now();
        return u;
    }

    /**
     * 게스트 경유 없이 신규 REGISTERED 사용자를 생성한다.
     *
     * <p>DB CHECK 제약 REGISTERED(활성) 분기:
     * role≠NULL, email≠NULL, promotedAt≠NULL, anonymizedAt=NULL.</p>
     *
     * @param id       UUIDv7 식별자 (애플리케이션 발급)
     * @param email    이메일 주소 (null 금지)
     * @param nickname 닉네임 (null 허용 — 나중에 별도 설정 가능)
     * @return 새 REGISTERED 상태 {@link User} 인스턴스
     */
    public static User newRegistered(final UUID id, final String email, final String nickname) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(email, "email");
        final Instant now = Instant.now();
        final User u = new User();
        u.id = id;
        u.accountState = AccountState.REGISTERED;
        u.role = UserRole.USER;
        u.email = email;
        u.nickname = nickname;
        u.promotedAt = now;
        u.lastActiveAt = now;
        return u;
    }

    /**
     * GUEST 사용자를 REGISTERED 상태로 승격한다.
     *
     * <p>이미 REGISTERED 상태이면 멱등하게 동작하며 예외를 던지지 않는다.
     * DB CHECK 제약 REGISTERED(활성) 분기 충족을 위해 role, email, promotedAt을 설정한다.</p>
     *
     * @param email    이메일 주소 (null 허용 — 호출자가 email을 모르는 경우)
     * @param nickname 닉네임 (null 허용 — 나중에 별도 설정 가능)
     */
    public void promote(final String email, final String nickname) {
        if (this.accountState == AccountState.REGISTERED) {
            return;
        }
        final Instant now = Instant.now();
        this.accountState = AccountState.REGISTERED;
        this.role = UserRole.USER;
        this.email = email;
        this.nickname = (nickname != null && !nickname.isBlank()) ? nickname.trim() : null;
        this.promotedAt = now;
        this.lastActiveAt = now;
    }

    /**
     * 닉네임을 변경한다.
     *
     * <p>REGISTERED 상태에서만 변경 가능하다.
     * 빈 문자열이나 공백만 있는 값은 거부한다.</p>
     *
     * @param nickname 변경할 닉네임
     * @throws IllegalStateException    GUEST 상태에서 변경 시도 시
     * @throws IllegalArgumentException 닉네임이 null 이거나 공백인 경우
     */
    public void changeNickname(final String nickname) {
        if (this.accountState != AccountState.REGISTERED) {
            throw new IllegalStateException("GUEST 상태에서는 닉네임을 변경할 수 없습니다.");
        }
        if (nickname == null || nickname.isBlank()) {
            throw new IllegalArgumentException("닉네임은 비어있을 수 없습니다.");
        }
        this.nickname = nickname.trim();
    }

    /**
     * 사용자 PII를 익명화한다 (소프트 삭제).
     *
     * <p>DB CHECK 제약 익명화 분기:
     * anonymizedAt≠NULL, email=NULL, nickname=NULL, profileImageUrl=NULL.</p>
     */
    public void anonymize() {
        this.email = null;
        this.nickname = null;
        this.profileImageUrl = null;
        this.guestId = null;
        this.anonymizedAt = Instant.now();
    }

    /**
     * 사용자 탈퇴 처리를 수행한다.
     *
     * <p>이미 익명화된 사용자({@code anonymizedAt != null})에 대해서는 멱등하게 동작한다.
     * REGISTERED 상태의 활성 사용자에 한해 {@link #anonymize()} 를 호출하여
     * PII 를 즉시 파기한다(개인정보보호법 제21조 준수).</p>
     *
     * @throws IllegalStateException GUEST 상태에서 탈퇴 시도 시
     */
    public void withdraw() {
        if (this.accountState == AccountState.GUEST) {
            throw new IllegalStateException("GUEST 상태에서는 탈퇴할 수 없습니다.");
        }
        if (this.anonymizedAt != null) {
            // 이미 익명화된 상태 — 멱등 처리
            return;
        }
        this.anonymize();
    }

    /**
     * 사용자가 탈퇴(익명화) 상태인지 확인한다.
     *
     * @return anonymizedAt 이 non-null 이면 {@code true}
     */
    public boolean isWithdrawn() {
        return this.anonymizedAt != null;
    }

    /**
     * 마지막 활동 시각을 현재 시각으로 갱신한다.
     */
    public void touch() {
        this.lastActiveAt = Instant.now();
    }

    /**
     * 게스트 쿠키 흡수 감사 시각을 기록한다.
     *
     * @param at 흡수 처리 시각 (null 금지)
     */
    public void markClaimed(final Instant at) {
        this.claimedAt = Objects.requireNonNull(at, "at");
    }

    /**
     * 프로필 이미지 URL을 변경한다.
     *
     * @param url 새 프로필 이미지 URL 또는 data URL (null이면 기존 값 유지)
     */
    public void updateProfileImageUrl(final String url) {
        if (url == null) {
            return;
        }
        this.profileImageUrl = url;
    }

    /**
     * 사용자가 REGISTERED 상태인지 확인한다.
     *
     * @return REGISTERED 이면 {@code true}
     */
    public boolean isRegistered() {
        return this.accountState == AccountState.REGISTERED;
    }

    /**
     * 관리자 권한을 부여한다.
     *
     * @throws IllegalStateException REGISTERED 상태가 아닌 경우
     */
    public void grantAdminRole() {
        if (this.accountState != AccountState.REGISTERED) {
            throw new IllegalStateException("GUEST 상태에서는 관리자 권한을 부여할 수 없습니다.");
        }
        this.role = UserRole.ADMIN;
    }

    /**
     * 사용자 역할을 변경한다.
     *
     * <p>REGISTERED 상태이고 익명화되지 않은 사용자에 대해서만 역할 변경을 허용한다.
     * 역할 변경 후 감사 로그 및 RT revoke 는 호출자 (AdminUserRoleService) 의 책임이다.</p>
     *
     * @param newRole 변경할 역할 (null 금지)
     * @throws IllegalStateException    GUEST 상태이거나 익명화된 경우
     * @throws IllegalArgumentException newRole 이 null 인 경우
     * @since 2026-05-19
     */
    public void changeRole(final UserRole newRole) {
        Objects.requireNonNull(newRole, "newRole must not be null");
        if (this.accountState != AccountState.REGISTERED) {
            throw new IllegalStateException("GUEST 상태에서는 역할을 변경할 수 없습니다.");
        }
        if (this.anonymizedAt != null) {
            throw new IllegalStateException("익명화된 사용자의 역할을 변경할 수 없습니다.");
        }
        this.role = newRole;
    }

    /**
     * 게스트 자격 흡수를 검증한다.
     *
     * <p>REGISTERED 상태인 사용자만 게스트 자격을 흡수할 수 있다.
     * 도메인 불변식 검증만 담당하며 실제 흡수 이력 기록은 호출자(UserClaimService)의 책임이다.</p>
     *
     * @throws IllegalStateException REGISTERED 상태가 아닌 경우
     * @since 2026-05-19
     */
    public void validateCanClaimGuest() {
        if (this.accountState != AccountState.REGISTERED) {
            throw new IllegalStateException("GUEST 상태에서는 게스트 자격을 흡수할 수 없습니다.");
        }
        if (this.anonymizedAt != null) {
            throw new IllegalStateException("익명화된 사용자는 게스트 자격을 흡수할 수 없습니다.");
        }
    }

    /**
     * bootstrap / 내부 전용으로 SUPER_ADMIN 역할을 부여한다.
     *
     * <p>Flyway 마이그레이션(V007) 및 관리 목적의 내부 초기화에서만 호출한다.
     * 일반 권한 변경 흐름에서는 {@link #changeRole(UserRole)} 을 사용한다.</p>
     *
     * @throws IllegalStateException REGISTERED 상태가 아닌 경우
     * @since 2026-05-19
     */
    public void grantSuperAdminRole() {
        if (this.accountState != AccountState.REGISTERED) {
            throw new IllegalStateException("GUEST 상태에서는 SUPER_ADMIN 권한을 부여할 수 없습니다.");
        }
        this.role = UserRole.SUPER_ADMIN;
    }
}
