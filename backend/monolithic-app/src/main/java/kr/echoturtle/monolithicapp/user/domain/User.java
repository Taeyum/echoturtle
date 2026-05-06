package kr.echoturtle.monolithicapp.user.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import kr.echoturtle.monolithicapp.common.persistence.BaseEntity;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * User Aggregate Root — {@code users} 테이블에 매핑되는 JPA 엔티티.
 *
 * <p>설계 근거: V1__init_schema.sql {@code users} 테이블, API spec 200_user-service-design-v3.</p>
 *
 * <p>PK(id)는 애플리케이션 레벨에서 UUIDv7로 발급한다 (DB 시퀀스 미사용).
 * {@code createdAt}/{@code updatedAt}은 {@link BaseEntity}의 JPA Auditing이 관리한다.
 * {@code updatedAt}은 DB 트리거({@code users_updated_at})도 갱신한다.</p>
 *
 * <p>상태 전이 규칙 (DB {@code users_state_role_consistency} CHECK 제약 준수):</p>
 * <ul>
 *   <li>GUEST: role=NULL, guestId≠NULL, email=NULL, promotedAt=NULL</li>
 *   <li>REGISTERED: role≠NULL, email≠NULL, promotedAt≠NULL</li>
 *   <li>익명화: anonymizedAt≠NULL이면 email/nickname/guestId 모두 NULL</li>
 * </ul>
 *
 * @since 2026-04-23
 */
@Entity
@Table(name = "users")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class User extends BaseEntity {

    @Id
    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "id", columnDefinition = "uuid")
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(name = "account_state", nullable = false, length = 16)
    private AccountState accountState;

    @Enumerated(EnumType.STRING)
    @Column(name = "role", length = 16)
    private UserRole role;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "guest_id", columnDefinition = "uuid")
    private UUID guestId;

    @Column(name = "email", length = 255)
    private String email;

    @Column(name = "nickname", length = 50)
    private String nickname;

    @Column(name = "profile_image_url", columnDefinition = "text")
    private String profileImageUrl;

    @Column(name = "promoted_at")
    private Instant promotedAt;

    @Column(name = "anonymized_at")
    private Instant anonymizedAt;

    @Column(name = "last_active_at", nullable = false)
    private Instant lastActiveAt;

    @Column(name = "claimed_at")
    private Instant claimedAt;

    /**
     * 내부 빌더 생성자 — {@link Builder}를 통해서만 호출한다.
     *
     * @param id            사용자 ID (UUIDv7)
     * @param accountState  계정 상태
     * @param role          사용자 역할 (GUEST이면 null)
     * @param guestId       게스트 ID (GUEST이면 not null)
     * @param email         이메일 (REGISTERED이면 not null)
     * @param nickname      닉네임 (nullable)
     * @param promotedAt    전환 시각 (REGISTERED이면 not null)
     * @param anonymizedAt  익명화 시각 (nullable)
     * @param lastActiveAt  마지막 활동 시각
     * @param claimedAt     게스트 쿠키 흡수 감사 시각
     */
    @Builder(access = AccessLevel.PRIVATE)
    private User(final UUID id, final AccountState accountState, final UserRole role,
                 final UUID guestId, final String email, final String nickname, final String profileImageUrl,
                 final Instant promotedAt, final Instant anonymizedAt, final Instant lastActiveAt,
                 final Instant claimedAt) {
        this.id = id;
        this.accountState = accountState;
        this.role = role;
        this.guestId = guestId;
        this.email = email;
        this.nickname = nickname;
        this.profileImageUrl = profileImageUrl;
        this.promotedAt = promotedAt;
        this.anonymizedAt = anonymizedAt;
        this.lastActiveAt = lastActiveAt;
        this.claimedAt = claimedAt;
    }

    /**
     * 신규 게스트 사용자 row를 생성하는 factory 메서드.
     *
     * <p>GUEST 상태 제약: role=NULL, guestId≠NULL, email=NULL, promotedAt=NULL.</p>
     *
     * @param id      애플리케이션에서 발급한 UUIDv7
     * @param guestId 게스트 세션 식별자 (UUIDv7)
     * @return 신규 게스트 User 인스턴스
     */
    public static User newGuest(final UUID id, final UUID guestId) {
        return User.builder()
                .id(id)
                .accountState(AccountState.GUEST)
                .role(null)
                .guestId(guestId)
                .email(null)
                .nickname(null)
                .profileImageUrl(null)
                .promotedAt(null)
                .anonymizedAt(null)
                .lastActiveAt(Instant.now())
                .claimedAt(null)
                .build();
    }

    /**
     * 게스트를 거치지 않고 신규 등록 회원 row를 생성하는 factory 메서드.
     *
     * <p>REGISTERED 상태 제약: role≠NULL, email≠NULL, promotedAt≠NULL.</p>
     *
     * @param id       애플리케이션에서 발급한 UUIDv7
     * @param email    이메일 주소
     * @param nickname 닉네임 (nullable)
     * @return 신규 등록 회원 User 인스턴스
     */
    public static User newRegistered(final UUID id, final String email, final String nickname) {
        final Instant now = Instant.now();
        return User.builder()
                .id(id)
                .accountState(AccountState.REGISTERED)
                .role(UserRole.USER)
                .guestId(null)
                .email(email)
                .nickname(nickname)
                .profileImageUrl(null)
                .promotedAt(now)
                .anonymizedAt(null)
                .lastActiveAt(now)
                .claimedAt(null)
                .build();
    }

    /**
     * 게스트 사용자를 등록 회원으로 전환한다.
     *
     * <p>REGISTERED 상태 제약을 충족하도록 role, email, promotedAt을 설정한다.
     * 이미 REGISTERED인 경우 {@link IllegalStateException}을 던진다.</p>
     *
     * @param email    이메일 주소
     * @param nickname 닉네임 (nullable)
     * @throws IllegalStateException 이미 REGISTERED 상태인 경우
     */
    public void promote(final String email, final String nickname) {
        if (this.accountState == AccountState.REGISTERED) {
            throw new IllegalStateException("이미 등록된 회원입니다");
        }
        final Instant now = Instant.now();
        this.accountState = AccountState.REGISTERED;
        this.role = UserRole.USER;
        this.email = email;
        this.nickname = nickname;
        this.profileImageUrl = null;
        this.promotedAt = now;
        this.lastActiveAt = now;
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
     * @param at 흡수 처리 시각
     */
    public void markClaimed(final Instant at) {
        this.claimedAt = Objects.requireNonNull(at, "claimedAt");
    }

    /**
     * 닉네임을 변경한다.
     *
     * @param name 새 닉네임 (null이면 기존 값 유지)
     */
    public void updateNickname(final String name) {
        if (name == null) {
            return;
        }
        this.nickname = name;
    }

    /**
     * 프로필 이미지를 변경한다.
     *
     * @param profileImageUrl 새 프로필 이미지 URL 또는 data URL (null이면 기존 값 유지)
     */
    public void updateProfileImageUrl(final String profileImageUrl) {
        if (profileImageUrl == null) {
            return;
        }
        this.profileImageUrl = profileImageUrl;
    }

    /**
     * 사용자의 역할을 변경한다.
     *
     * <p>이 메서드는 변경 invariant 만 책임지며 호출자 검증 ("요청자 ≠ 대상" 등) 은
     * application 레이어 책임이다.</p>
     *
     * <p><b>설계 계약:</b> 익명화된 사용자는 {@code accountState} 가 여전히
     * {@code REGISTERED} 로 남아 있고 {@code anonymizedAt} 칼럼으로 구분된다.
     * 따라서 1차 가드 ({@code accountState != REGISTERED}) 만으로는 익명화
     * 사용자를 차단하지 못하므로 반드시 2차 가드 ({@code anonymizedAt != null})
     * 도 함께 검사한다. 향후 새 도메인 메서드를 추가할 때 동일 가드 패턴을
     * 빠뜨리지 않도록 주의한다.</p>
     *
     * <p>같은 role 재할당은 도메인 레벨에서는 통과하고, application 레이어에서
     * SAME_ROLE_NOOP 정책을 적용한다.</p>
     *
     * @param newRole 변경할 새 역할 (null 금지)
     * @throws NullPointerException newRole 이 null 인 경우
     * @throws IllegalStateException accountState 가 REGISTERED 가 아니거나 익명화된 사용자인 경우
     * @since 2026-04-30
     */
    public void changeRole(final UserRole newRole) {
        Objects.requireNonNull(newRole, "newRole");
        if (this.accountState != AccountState.REGISTERED) {
            throw new IllegalStateException("GUEST 또는 비등록 사용자의 역할은 변경할 수 없습니다");
        }
        if (this.anonymizedAt != null) {
            throw new IllegalStateException("탈퇴한 사용자의 역할은 변경할 수 없습니다");
        }
        this.role = newRole;
        this.lastActiveAt = Instant.now();
    }

    /**
     * 사용자 PII를 익명화한다 (소프트 삭제).
     *
     * <p>DB {@code users_state_role_consistency} CHECK 제약의 익명화 분기:
     * anonymizedAt≠NULL이면 email/nickname/guestId가 모두 NULL이어야 한다.</p>
     */
    public void anonymize() {
        this.email = null;
        this.nickname = null;
        this.profileImageUrl = null;
        this.guestId = null;
        this.anonymizedAt = Instant.now();
    }
}
