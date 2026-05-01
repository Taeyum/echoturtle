package kr.echoturtle.monolithicapp.user.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link User#changeRole(UserRole)} edge case 단위 테스트.
 *
 * @since 2026-05-01
 */
@DisplayName("User changeRole edge case 단위 테스트")
class UserChangeRoleEdgeTest {

    @Test
    @DisplayName("USER 에서 SUPER_ADMIN 으로 직접 승격할 수 있다")
    void userToSuperAdminDirectly() {
        // Given
        final User user = User.newRegistered(UUID.randomUUID(), "direct-super-admin@example.com", null);

        // When
        user.changeRole(UserRole.SUPER_ADMIN);

        // Then
        assertThat(user.getRole()).isEqualTo(UserRole.SUPER_ADMIN);
    }

    @Test
    @DisplayName("changeRole 호출은 promotedAt 을 변경하지 않는다")
    void promotedAtUnchanged() {
        // Given
        final User user = User.newRegistered(UUID.randomUUID(), "promoted-at@example.com", null);
        final Instant promotedAt = user.getPromotedAt();

        // When
        user.changeRole(UserRole.ADMIN);

        // Then
        assertThat(user.getPromotedAt()).isEqualTo(promotedAt);
    }
}
