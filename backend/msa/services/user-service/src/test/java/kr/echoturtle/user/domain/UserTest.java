package kr.echoturtle.user.domain;

import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@link User} 도메인 엔티티 유닛 테스트.
 */
@DisplayName("User 도메인 엔티티 테스트")
class UserTest {

    @Nested
    @DisplayName("createGuest() — 게스트 생성")
    class CreateGuest {

        @Test
        @DisplayName("Happy: 전달한 UUID와 GUEST 상태로 사용자가 생성된다")
        void happy_createGuest_hasGuestState() {
            UUID id = UUID.randomUUID();
            User user = User.createGuest(id);

            assertThat(user.getId()).isEqualTo(id);
            assertThat(user.getAccountState()).isEqualTo(AccountState.GUEST);
            assertThat(user.getRole()).isEqualTo(UserRole.USER);
            assertThat(user.getNickname()).isNull();
        }

        @Test
        @DisplayName("Negative: id가 null이면 NullPointerException을 던진다")
        void negative_createGuest_nullId_throwsNpe() {
            assertThatThrownBy(() -> User.createGuest(null))
                .isInstanceOf(NullPointerException.class);
        }
    }

    @Nested
    @DisplayName("promote() — GUEST → REGISTERED 승격")
    class Promote {

        @Test
        @DisplayName("Happy: GUEST 사용자가 REGISTERED로 전환되고 닉네임이 설정된다")
        void happy_promote_changesStateAndNickname() {
            User user = User.createGuest(UUID.randomUUID());
            user.promote("홍길동");

            assertThat(user.getAccountState()).isEqualTo(AccountState.REGISTERED);
            assertThat(user.getNickname()).isEqualTo("홍길동");
            assertThat(user.isRegistered()).isTrue();
        }

        @Test
        @DisplayName("Edge: 이미 REGISTERED 상태이면 멱등하게 동작한다")
        void edge_promote_idempotent() {
            User user = User.createGuest(UUID.randomUUID());
            user.promote("첫닉네임");
            user.promote("두번째닉네임");  // 멱등 — 상태 변경 없음

            assertThat(user.getNickname()).isEqualTo("첫닉네임");
        }

        @Test
        @DisplayName("Edge: 닉네임이 공백만이면 null로 유지된다")
        void edge_promote_blankNicknameIsIgnored() {
            User user = User.createGuest(UUID.randomUUID());
            user.promote("   ");

            assertThat(user.getNickname()).isNull();
        }
    }

    @Nested
    @DisplayName("changeNickname() — 닉네임 변경")
    class ChangeNickname {

        @Test
        @DisplayName("Happy: REGISTERED 사용자의 닉네임이 변경된다")
        void happy_changeNickname_success() {
            User user = User.createGuest(UUID.randomUUID());
            user.promote("초기닉네임");
            user.changeNickname("변경닉네임");

            assertThat(user.getNickname()).isEqualTo("변경닉네임");
        }

        @Test
        @DisplayName("Edge: 닉네임 앞뒤 공백은 trim 처리된다")
        void edge_changeNickname_trimmed() {
            User user = User.createGuest(UUID.randomUUID());
            user.promote(null);
            user.changeNickname("  공백포함  ");

            assertThat(user.getNickname()).isEqualTo("공백포함");
        }

        @Test
        @DisplayName("Negative: GUEST 상태에서 닉네임 변경 시 IllegalStateException이 발생한다")
        void negative_changeNickname_guestState_throwsIllegalState() {
            User user = User.createGuest(UUID.randomUUID());

            assertThatThrownBy(() -> user.changeNickname("닉네임"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("GUEST 상태에서는");
        }

        @Test
        @DisplayName("Negative: 닉네임이 null이면 IllegalArgumentException이 발생한다")
        void negative_changeNickname_nullNickname_throwsIllegalArgument() {
            User user = User.createGuest(UUID.randomUUID());
            user.promote(null);

            assertThatThrownBy(() -> user.changeNickname(null))
                .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("Negative: 닉네임이 공백만이면 IllegalArgumentException이 발생한다")
        void negative_changeNickname_blankNickname_throwsIllegalArgument() {
            User user = User.createGuest(UUID.randomUUID());
            user.promote(null);

            assertThatThrownBy(() -> user.changeNickname("  "))
                .isInstanceOf(IllegalArgumentException.class);
        }
    }
}
