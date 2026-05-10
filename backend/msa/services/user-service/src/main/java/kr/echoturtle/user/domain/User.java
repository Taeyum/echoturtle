package kr.echoturtle.user.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.util.Objects;
import java.util.UUID;
import kr.echoturtle.common.domain.BaseEntity;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * User 도메인 Aggregate Root.
 *
 * <p>사용자의 계정 상태(GUEST → REGISTERED) 전이와 닉네임 설정을 관리한다.
 * UUIDv7 PK는 애플리케이션 레이어에서 발급한다 ({@link kr.echoturtle.common.domain.UuidV7Generator}).
 * 동시 닉네임 수정 충돌을 {@code @Version} Optimistic Lock으로 방어한다.</p>
 *
 * <p>불변식:
 * <ul>
 *   <li>닉네임은 REGISTERED 상태에서만 변경 가능하다.</li>
 *   <li>GUEST → REGISTERED 전이는 {@link #promote(String)} 1회만 수행한다.</li>
 *   <li>cross-domain FK는 허용하지 않는다. 다른 서비스 Aggregate는 UUID 참조로만 연결한다.</li>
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

    /** 사용자 권한 (USER | ADMIN). */
    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 32)
    private UserRole role;

    /** 닉네임 — REGISTERED 이후 설정 가능. null 허용. */
    @Column(name = "nickname", length = 64)
    private String nickname;

    /** Optimistic Lock — 동시 닉네임 수정 충돌 방어. */
    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    /**
     * GUEST 상태의 신규 사용자를 생성한다.
     *
     * <p>UUIDv7 발급은 호출자(Application Service)가 수행한다.
     * accountState=GUEST, role=USER 로 초기화된다.</p>
     *
     * @param id UUIDv7 식별자
     * @return 새 {@link User} 인스턴스
     */
    public static User createGuest(UUID id) {
        Objects.requireNonNull(id, "id must not be null");
        User user = new User();
        user.id = id;
        user.accountState = AccountState.GUEST;
        user.role = UserRole.USER;
        return user;
    }

    /**
     * GUEST 사용자를 REGISTERED 상태로 승격한다.
     *
     * <p>이미 REGISTERED 상태이면 멱등하게 동작하며 예외를 던지지 않는다.</p>
     *
     * @param nickname 닉네임 (null 허용 — 나중에 별도 설정 가능)
     */
    public void promote(String nickname) {
        if (this.accountState == AccountState.REGISTERED) {
            return;
        }
        this.accountState = AccountState.REGISTERED;
        if (nickname != null && !nickname.isBlank()) {
            this.nickname = nickname.trim();
        }
    }

    /**
     * 닉네임을 변경한다.
     *
     * <p>REGISTERED 상태에서만 변경 가능하다.
     * 빈 문자열이나 공백만 있는 값은 거부한다.</p>
     *
     * @param nickname 변경할 닉네임
     * @throws IllegalStateException   GUEST 상태에서 변경 시도 시
     * @throws IllegalArgumentException 닉네임이 null 이거나 공백인 경우
     */
    public void changeNickname(String nickname) {
        if (this.accountState != AccountState.REGISTERED) {
            throw new IllegalStateException("GUEST 상태에서는 닉네임을 변경할 수 없습니다.");
        }
        if (nickname == null || nickname.isBlank()) {
            throw new IllegalArgumentException("닉네임은 비어있을 수 없습니다.");
        }
        this.nickname = nickname.trim();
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
     */
    public void grantAdminRole() {
        this.role = UserRole.ADMIN;
    }
}
