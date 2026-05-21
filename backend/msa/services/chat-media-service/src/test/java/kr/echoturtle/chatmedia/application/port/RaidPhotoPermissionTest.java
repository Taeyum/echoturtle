package kr.echoturtle.chatmedia.application.port;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * RaidPhotoPermission 단위 테스트.
 *
 * @since 2026-05-13
 */
@DisplayName("RaidPhotoPermission")
class RaidPhotoPermissionTest {

    @Test
    @DisplayName("admin 은 삭제할 수 있다")
    void canDelete_admin_true() {
        final UUID requesterId = UUID.randomUUID();
        final RaidPhotoPermission permission = new RaidPhotoPermission(
                UUID.randomUUID(), requesterId, null, null, false, true);

        assertThat(permission.canDelete()).isTrue();
    }

    @Test
    @DisplayName("업로더는 삭제할 수 있다")
    void canDelete_uploader_true() {
        final UUID requesterId = UUID.randomUUID();
        final RaidPhotoPermission permission = new RaidPhotoPermission(
                UUID.randomUUID(), requesterId, null, requesterId, false, false);

        assertThat(permission.canDelete()).isTrue();
    }

    @Test
    @DisplayName("주최자는 삭제할 수 있다")
    void canDelete_host_true() {
        final UUID requesterId = UUID.randomUUID();
        final RaidPhotoPermission permission = new RaidPhotoPermission(
                UUID.randomUUID(), requesterId, requesterId, UUID.randomUUID(), false, false);

        assertThat(permission.canDelete()).isTrue();
    }

    @Test
    @DisplayName("업로더·주최자·관리자가 아니면 삭제할 수 없다")
    void canDelete_outsider_false() {
        final RaidPhotoPermission permission = new RaidPhotoPermission(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), true, false);

        assertThat(permission.canDelete()).isFalse();
    }
}
