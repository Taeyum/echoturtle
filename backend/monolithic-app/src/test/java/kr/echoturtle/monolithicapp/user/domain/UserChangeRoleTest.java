package kr.echoturtle.monolithicapp.user.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@link User#changeRole} 도메인 가드를 검증하는 단위 테스트.
 *
 * @since 2026-04-30
 */
class UserChangeRoleTest {

    @Nested
    @DisplayName("성공 케이스")
    class 성공 {

        @Test
        @DisplayName("REGISTERED 사용자의 role 을 USER → ADMIN 으로 변경하면 role 이 갱신된다")
        void REGISTERED_사용자_역할_변경_성공() {
            // Given
            final User user = User.newRegistered(UUID.randomUUID(), "test@example.com", "nick");

            // When
            user.changeRole(UserRole.ADMIN);

            // Then
            assertThat(user.getRole()).isEqualTo(UserRole.ADMIN);
            assertThat(user.getEmail()).isEqualTo("test@example.com");
            assertThat(user.getNickname()).isEqualTo("nick");
            assertThat(user.getAccountState()).isEqualTo(AccountState.REGISTERED);
        }

        @Test
        @DisplayName("같은 role 로 재할당해도 도메인은 예외를 던지지 않는다")
        void 같은_role_재할당은_도메인_레벨에서_통과한다() {
            // Given
            final User user = User.newRegistered(UUID.randomUUID(), "u@x.com", null);
            final Instant before = user.getLastActiveAt();

            // When
            user.changeRole(UserRole.USER); // 같은 role

            // Then — application 레이어에서 SAME_ROLE_NOOP 결정, 도메인은 통과
            assertThat(user.getRole()).isEqualTo(UserRole.USER);
            assertThat(user.getLastActiveAt()).isAfterOrEqualTo(before);
        }
    }

    @Nested
    @DisplayName("경계 케이스")
    class 경계 {

        @Test
        @DisplayName("newRole 이 null 이면 NullPointerException 이 발생한다")
        void null_role_NPE() {
            // Given
            final User user = User.newRegistered(UUID.randomUUID(), "a@b.com", null);

            // When / Then
            assertThatThrownBy(() -> user.changeRole(null))
                    .isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("newRole");
        }
    }

    @Nested
    @DisplayName("실패 케이스")
    class 실패 {

        @Test
        @DisplayName("GUEST 사용자의 role 변경 시도는 IllegalStateException 이 발생한다")
        void GUEST_사용자_역할_변경_불가() {
            // Given
            final User guest = User.newGuest(UUID.randomUUID(), UUID.randomUUID());

            // When / Then
            assertThatThrownBy(() -> guest.changeRole(UserRole.ADMIN))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("GUEST");
        }

        @Test
        @DisplayName("익명화된 사용자의 role 변경 시도는 IllegalStateException 이 발생한다")
        void 익명화된_사용자_역할_변경_불가() {
            // Given
            final User user = User.newRegistered(UUID.randomUUID(), "del@x.com", null);
            user.anonymize();

            // When / Then
            assertThatThrownBy(() -> user.changeRole(UserRole.ADMIN))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("탈퇴");
        }
    }
}
