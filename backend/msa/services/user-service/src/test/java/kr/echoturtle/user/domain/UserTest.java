package kr.echoturtle.user.domain;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@link User} 도메인 엔티티 유닛 테스트.
 *
 * <p>Happy:Edge:Negative = 40:30:30 분배.</p>
 */
@DisplayName("User 도메인 엔티티 테스트")
class UserTest {

    @Nested
    @DisplayName("newGuest() — 게스트 생성")
    class NewGuest {

        @Test
        @DisplayName("Happy: 전달한 UUID와 GUEST 상태로 사용자가 생성된다")
        void happy_newGuest_hasGuestState() {
            UUID id = UUID.randomUUID();
            UUID guestId = UUID.randomUUID();
            User user = User.newGuest(id, guestId);

            assertThat(user.getId()).isEqualTo(id);
            assertThat(user.getGuestId()).isEqualTo(guestId);
            assertThat(user.getAccountState()).isEqualTo(AccountState.GUEST);
            assertThat(user.getRole()).isNull();
            assertThat(user.getNickname()).isNull();
            assertThat(user.getEmail()).isNull();
            assertThat(user.getLastActiveAt()).isNotNull();
        }

        @Test
        @DisplayName("Negative: id가 null이면 NullPointerException을 던진다")
        void negative_newGuest_nullId_throwsNpe() {
            assertThatThrownBy(() -> User.newGuest(null, UUID.randomUUID()))
                .isInstanceOf(NullPointerException.class);
        }

        @Test
        @DisplayName("Negative: guestId가 null이면 NullPointerException을 던진다")
        void negative_newGuest_nullGuestId_throwsNpe() {
            assertThatThrownBy(() -> User.newGuest(UUID.randomUUID(), null))
                .isInstanceOf(NullPointerException.class);
        }
    }

    @Nested
    @DisplayName("newRegistered() — 신규 등록 회원 생성")
    class NewRegistered {

        @Test
        @DisplayName("Happy: REGISTERED 상태와 email/promotedAt/lastActiveAt이 설정된다")
        void happy_newRegistered_hasRegisteredState() {
            UUID id = UUID.randomUUID();
            User user = User.newRegistered(id, "user@example.com", "홍길동");

            assertThat(user.getId()).isEqualTo(id);
            assertThat(user.getAccountState()).isEqualTo(AccountState.REGISTERED);
            assertThat(user.getRole()).isEqualTo(UserRole.USER);
            assertThat(user.getEmail()).isEqualTo("user@example.com");
            assertThat(user.getNickname()).isEqualTo("홍길동");
            assertThat(user.getPromotedAt()).isNotNull();
            assertThat(user.getLastActiveAt()).isNotNull();
            assertThat(user.getAnonymizedAt()).isNull();
        }

        @Test
        @DisplayName("Edge: nickname이 null이어도 생성에 성공한다")
        void edge_newRegistered_nullNicknameAllowed() {
            User user = User.newRegistered(UUID.randomUUID(), "user@example.com", null);

            assertThat(user.getNickname()).isNull();
            assertThat(user.getAccountState()).isEqualTo(AccountState.REGISTERED);
        }

        @Test
        @DisplayName("Negative: id가 null이면 NullPointerException을 던진다")
        void negative_newRegistered_nullId_throwsNpe() {
            assertThatThrownBy(() -> User.newRegistered(null, "user@example.com", null))
                .isInstanceOf(NullPointerException.class);
        }

        @Test
        @DisplayName("Negative: email이 null이면 NullPointerException을 던진다")
        void negative_newRegistered_nullEmail_throwsNpe() {
            assertThatThrownBy(() -> User.newRegistered(UUID.randomUUID(), null, null))
                .isInstanceOf(NullPointerException.class);
        }
    }

    @Nested
    @DisplayName("promote() — GUEST → REGISTERED 승격")
    class Promote {

        @Test
        @DisplayName("Happy: GUEST 사용자가 REGISTERED로 전환되고 email/닉네임이 설정된다")
        void happy_promote_changesStateAndFields() {
            User user = User.newGuest(UUID.randomUUID(), UUID.randomUUID());
            user.promote("user@example.com", "홍길동");

            assertThat(user.getAccountState()).isEqualTo(AccountState.REGISTERED);
            assertThat(user.getEmail()).isEqualTo("user@example.com");
            assertThat(user.getNickname()).isEqualTo("홍길동");
            assertThat(user.getRole()).isEqualTo(UserRole.USER);
            assertThat(user.getPromotedAt()).isNotNull();
            assertThat(user.isRegistered()).isTrue();
        }

        @Test
        @DisplayName("Edge: 이미 REGISTERED 상태이면 멱등하게 동작한다")
        void edge_promote_idempotent() {
            User user = User.newGuest(UUID.randomUUID(), UUID.randomUUID());
            user.promote("first@example.com", "첫닉네임");
            user.promote("second@example.com", "두번째닉네임");  // 멱등 — 상태 변경 없음

            assertThat(user.getNickname()).isEqualTo("첫닉네임");
            assertThat(user.getEmail()).isEqualTo("first@example.com");
        }

        @Test
        @DisplayName("Edge: 닉네임이 공백만이면 null로 유지된다")
        void edge_promote_blankNicknameIsIgnored() {
            User user = User.newGuest(UUID.randomUUID(), UUID.randomUUID());
            user.promote("user@example.com", "   ");

            assertThat(user.getNickname()).isNull();
        }

        @Test
        @DisplayName("Edge: email이 null이어도 승격은 성공한다")
        void edge_promote_nullEmailAllowed() {
            User user = User.newGuest(UUID.randomUUID(), UUID.randomUUID());
            user.promote(null, "닉네임");

            assertThat(user.getAccountState()).isEqualTo(AccountState.REGISTERED);
            assertThat(user.getEmail()).isNull();
        }
    }

    @Nested
    @DisplayName("anonymize() — PII 익명화")
    class Anonymize {

        @Test
        @DisplayName("Happy: REGISTERED 사용자를 익명화하면 PII 필드가 모두 null이 된다")
        void happy_anonymize_nullifiesPii() {
            User user = User.newRegistered(UUID.randomUUID(), "user@example.com", "홍길동");
            user.anonymize();

            assertThat(user.getEmail()).isNull();
            assertThat(user.getNickname()).isNull();
            assertThat(user.getProfileImageUrl()).isNull();
            assertThat(user.getGuestId()).isNull();
            assertThat(user.getAnonymizedAt()).isNotNull();
        }

        @Test
        @DisplayName("Edge: 이미 익명화된 사용자를 다시 익명화하면 anonymizedAt이 갱신된다")
        void edge_anonymize_canBeCalledTwice() {
            User user = User.newRegistered(UUID.randomUUID(), "user@example.com", "홍길동");
            user.anonymize();
            Instant firstAnonymizedAt = user.getAnonymizedAt();

            user.anonymize();

            assertThat(user.getAnonymizedAt()).isAfterOrEqualTo(firstAnonymizedAt);
        }
    }

    @Nested
    @DisplayName("touch() — 마지막 활동 시각 갱신")
    class Touch {

        @Test
        @DisplayName("Happy: touch() 호출 시 lastActiveAt이 현재 시각으로 갱신된다")
        void happy_touch_updatesLastActiveAt() {
            User user = User.newGuest(UUID.randomUUID(), UUID.randomUUID());
            Instant before = user.getLastActiveAt();

            user.touch();

            assertThat(user.getLastActiveAt()).isAfterOrEqualTo(before);
        }
    }

    @Nested
    @DisplayName("markClaimed() — 게스트 쿠키 흡수 시각 기록")
    class MarkClaimed {

        @Test
        @DisplayName("Happy: markClaimed() 호출 시 claimedAt이 설정된다")
        void happy_markClaimed_setsClaimedAt() {
            User user = User.newGuest(UUID.randomUUID(), UUID.randomUUID());
            Instant at = Instant.now();
            user.markClaimed(at);

            assertThat(user.getClaimedAt()).isEqualTo(at);
        }

        @Test
        @DisplayName("Negative: at이 null이면 NullPointerException을 던진다")
        void negative_markClaimed_nullAt_throwsNpe() {
            User user = User.newGuest(UUID.randomUUID(), UUID.randomUUID());

            assertThatThrownBy(() -> user.markClaimed(null))
                .isInstanceOf(NullPointerException.class);
        }
    }

    @Nested
    @DisplayName("updateProfileImageUrl() — 프로필 이미지 변경")
    class UpdateProfileImageUrl {

        @Test
        @DisplayName("Happy: url이 있으면 profileImageUrl이 변경된다")
        void happy_updateProfileImageUrl_setsUrl() {
            User user = User.newRegistered(UUID.randomUUID(), "user@example.com", "홍길동");
            user.updateProfileImageUrl("https://example.com/image.png");

            assertThat(user.getProfileImageUrl()).isEqualTo("https://example.com/image.png");
        }

        @Test
        @DisplayName("Edge: url이 null이면 기존 값을 유지한다")
        void edge_updateProfileImageUrl_nullUrlKeepsExisting() {
            User user = User.newRegistered(UUID.randomUUID(), "user@example.com", "홍길동");
            user.updateProfileImageUrl("https://example.com/original.png");
            user.updateProfileImageUrl(null);

            assertThat(user.getProfileImageUrl()).isEqualTo("https://example.com/original.png");
        }
    }

    @Nested
    @DisplayName("changeNickname() — 닉네임 변경")
    class ChangeNickname {

        @Test
        @DisplayName("Happy: REGISTERED 사용자의 닉네임이 변경된다")
        void happy_changeNickname_success() {
            User user = User.newGuest(UUID.randomUUID(), UUID.randomUUID());
            user.promote("user@example.com", "초기닉네임");
            user.changeNickname("변경닉네임");

            assertThat(user.getNickname()).isEqualTo("변경닉네임");
        }

        @Test
        @DisplayName("Edge: 닉네임 앞뒤 공백은 trim 처리된다")
        void edge_changeNickname_trimmed() {
            User user = User.newGuest(UUID.randomUUID(), UUID.randomUUID());
            user.promote("user@example.com", null);
            user.changeNickname("  공백포함  ");

            assertThat(user.getNickname()).isEqualTo("공백포함");
        }

        @Test
        @DisplayName("Negative: GUEST 상태에서 닉네임 변경 시 IllegalStateException이 발생한다")
        void negative_changeNickname_guestState_throwsIllegalState() {
            User user = User.newGuest(UUID.randomUUID(), UUID.randomUUID());

            assertThatThrownBy(() -> user.changeNickname("닉네임"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("GUEST 상태에서는");
        }

        @Test
        @DisplayName("Negative: 닉네임이 null이면 IllegalArgumentException이 발생한다")
        void negative_changeNickname_nullNickname_throwsIllegalArgument() {
            User user = User.newGuest(UUID.randomUUID(), UUID.randomUUID());
            user.promote("user@example.com", null);

            assertThatThrownBy(() -> user.changeNickname(null))
                .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("Negative: 닉네임이 공백만이면 IllegalArgumentException이 발생한다")
        void negative_changeNickname_blankNickname_throwsIllegalArgument() {
            User user = User.newGuest(UUID.randomUUID(), UUID.randomUUID());
            user.promote("user@example.com", null);

            assertThatThrownBy(() -> user.changeNickname("  "))
                .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("grantAdminRole() — 관리자 권한 부여")
    class GrantAdminRole {

        @Test
        @DisplayName("Happy: REGISTERED 사용자에게 ADMIN 권한이 부여된다")
        void happy_grantAdminRole_success() {
            User user = User.newRegistered(UUID.randomUUID(), "admin@example.com", "관리자");
            user.grantAdminRole();

            assertThat(user.getRole()).isEqualTo(UserRole.ADMIN);
        }

        @Test
        @DisplayName("Negative: GUEST 상태에서 grantAdminRole 시 IllegalStateException이 발생한다")
        void negative_grantAdminRole_guestState_throwsIllegalState() {
            User user = User.newGuest(UUID.randomUUID(), UUID.randomUUID());

            assertThatThrownBy(() -> user.grantAdminRole())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("GUEST 상태에서는");
        }
    }

    @Nested
    @DisplayName("changeRole() — 역할 변경")
    class ChangeRole {

        @Test
        @DisplayName("Happy: REGISTERED 사용자의 역할이 변경된다")
        void happy_changeRole_registered_success() {
            User user = User.newRegistered(UUID.randomUUID(), "user@example.com", "홍길동");

            user.changeRole(UserRole.ADMIN);

            assertThat(user.getRole()).isEqualTo(UserRole.ADMIN);
        }

        @Test
        @DisplayName("Happy: ADMIN → SUPER_ADMIN 으로 변경된다")
        void happy_changeRole_adminToSuperAdmin() {
            User user = User.newRegistered(UUID.randomUUID(), "user@example.com", "관리자");
            user.grantAdminRole();

            user.changeRole(UserRole.SUPER_ADMIN);

            assertThat(user.getRole()).isEqualTo(UserRole.SUPER_ADMIN);
        }

        @Test
        @DisplayName("Edge: 동일 역할로 변경 시 role 값이 유지된다")
        void edge_changeRole_sameRole_noChange() {
            User user = User.newRegistered(UUID.randomUUID(), "user@example.com", "홍길동");

            user.changeRole(UserRole.USER);

            assertThat(user.getRole()).isEqualTo(UserRole.USER);
        }

        @Test
        @DisplayName("Negative: GUEST 상태에서 changeRole 시 IllegalStateException 이 발생한다")
        void negative_changeRole_guestState_throwsIllegalState() {
            User user = User.newGuest(UUID.randomUUID(), UUID.randomUUID());

            assertThatThrownBy(() -> user.changeRole(UserRole.ADMIN))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("GUEST 상태에서는");
        }

        @Test
        @DisplayName("Negative: 익명화된 사용자에게 changeRole 시 IllegalStateException 이 발생한다")
        void negative_changeRole_anonymized_throwsIllegalState() {
            User user = User.newRegistered(UUID.randomUUID(), "user@example.com", "홍길동");
            user.anonymize();

            assertThatThrownBy(() -> user.changeRole(UserRole.ADMIN))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("익명화된");
        }

        @Test
        @DisplayName("Negative: newRole 이 null 이면 NullPointerException 이 발생한다")
        void negative_changeRole_nullRole_throwsNpe() {
            User user = User.newRegistered(UUID.randomUUID(), "user@example.com", "홍길동");

            assertThatThrownBy(() -> user.changeRole(null))
                .isInstanceOf(NullPointerException.class);
        }
    }

    @Nested
    @DisplayName("grantSuperAdminRole() — SUPER_ADMIN 부여")
    class GrantSuperAdminRole {

        @Test
        @DisplayName("Happy: REGISTERED 사용자에게 SUPER_ADMIN 이 부여된다")
        void happy_grantSuperAdminRole_success() {
            User user = User.newRegistered(UUID.randomUUID(), "cso@example.com", "CSO");

            user.grantSuperAdminRole();

            assertThat(user.getRole()).isEqualTo(UserRole.SUPER_ADMIN);
        }

        @Test
        @DisplayName("Negative: GUEST 상태에서 grantSuperAdminRole 시 IllegalStateException 이 발생한다")
        void negative_grantSuperAdminRole_guestState_throwsIllegalState() {
            User user = User.newGuest(UUID.randomUUID(), UUID.randomUUID());

            assertThatThrownBy(() -> user.grantSuperAdminRole())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("GUEST 상태에서는");
        }
    }

    @Nested
    @DisplayName("withdraw() / isWithdrawn() — 탈퇴 처리")
    class Withdraw {

        @Test
        @DisplayName("Happy: REGISTERED 사용자 탈퇴 시 PII 가 즉시 익명화되고 isWithdrawn() 은 true 를 반환한다")
        void happy_withdraw_anonymizesPii() {
            User user = User.newRegistered(UUID.randomUUID(), "hong@example.com", "홍길동");
            user.withdraw();

            assertThat(user.getEmail()).isNull();
            assertThat(user.getNickname()).isNull();
            assertThat(user.getProfileImageUrl()).isNull();
            assertThat(user.getAnonymizedAt()).isNotNull();
            assertThat(user.isWithdrawn()).isTrue();
        }

        @Test
        @DisplayName("Edge: 이미 익명화된 사용자 재탈퇴 시 멱등하게 처리된다 (예외 없음)")
        void edge_withdraw_alreadyWithdrawn_idempotent() {
            User user = User.newRegistered(UUID.randomUUID(), "hong@example.com", "홍길동");
            user.withdraw();
            Instant firstAnonymizedAt = user.getAnonymizedAt();

            // 두 번째 호출 — 멱등
            user.withdraw();

            assertThat(user.getAnonymizedAt()).isEqualTo(firstAnonymizedAt);
            assertThat(user.isWithdrawn()).isTrue();
        }

        @Test
        @DisplayName("Edge: 탈퇴 전 isWithdrawn() 은 false 를 반환한다")
        void edge_isWithdrawn_beforeWithdraw_isFalse() {
            User user = User.newRegistered(UUID.randomUUID(), "hong@example.com", "홍길동");

            assertThat(user.isWithdrawn()).isFalse();
        }

        @Test
        @DisplayName("Negative: GUEST 상태 탈퇴 시도 시 IllegalStateException 을 던진다")
        void negative_withdraw_guestState_throwsIllegalState() {
            User user = User.newGuest(UUID.randomUUID(), UUID.randomUUID());

            assertThatThrownBy(() -> user.withdraw())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("GUEST 상태에서는 탈퇴할 수 없습니다");
        }
    }
}
