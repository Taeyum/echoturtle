package kr.echoturtle.notification.domain;

import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@link Notification} 도메인 엔티티 유닛 테스트.
 */
@DisplayName("Notification 도메인 엔티티 테스트")
class NotificationTest {

    @Nested
    @DisplayName("create() — 알림 생성")
    class Create {

        @Test
        @DisplayName("Happy: 전달한 값으로 알림이 생성되고 초기 is_read=false이다")
        void happy_create_initiallyUnread() {
            UUID id = UUID.randomUUID();
            UUID envelopeId = UUID.randomUUID();
            UUID recipientId = UUID.randomUUID();
            Notification n = Notification.create(
                id, envelopeId, recipientId, NotificationType.RAID_COMPLETED,
                "제목", "본문", null
            );

            assertThat(n.getId()).isEqualTo(id);
            assertThat(n.getEnvelopeId()).isEqualTo(envelopeId);
            assertThat(n.getRecipientId()).isEqualTo(recipientId);
            assertThat(n.getNotificationType()).isEqualTo(NotificationType.RAID_COMPLETED);
            assertThat(n.isRead()).isFalse();
            assertThat(n.isUnread()).isTrue();
        }

        @Test
        @DisplayName("Happy: actionUrl이 null이어도 생성에 성공한다")
        void happy_create_nullActionUrl() {
            Notification n = Notification.create(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), NotificationType.SYSTEM,
                "제목", "본문", null
            );
            assertThat(n.getActionUrl()).isNull();
        }

        @Test
        @DisplayName("Negative: envelopeId가 null이면 NullPointerException이 발생한다")
        void negative_create_nullEnvelopeId() {
            assertThatThrownBy(() -> Notification.create(
                UUID.randomUUID(), null, UUID.randomUUID(), NotificationType.SYSTEM, "제목", "본문", null
            )).isInstanceOf(NullPointerException.class);
        }

        @Test
        @DisplayName("Negative: recipientId가 null이면 NullPointerException이 발생한다")
        void negative_create_nullRecipientId() {
            assertThatThrownBy(() -> Notification.create(
                UUID.randomUUID(), UUID.randomUUID(), null, NotificationType.SYSTEM, "제목", "본문", null
            )).isInstanceOf(NullPointerException.class);
        }

        @Test
        @DisplayName("Negative: title이 null이면 NullPointerException이 발생한다")
        void negative_create_nullTitle() {
            assertThatThrownBy(() -> Notification.create(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), NotificationType.SYSTEM, null, "본문", null
            )).isInstanceOf(NullPointerException.class);
        }
    }

    @Nested
    @DisplayName("markRead() — 읽음 처리")
    class MarkRead {

        @Test
        @DisplayName("Happy: 읽지 않은 알림을 읽음 처리하면 is_read=true가 된다")
        void happy_markRead_changesReadFlag() {
            Notification n = Notification.create(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), NotificationType.PHOTO_CONFIRMED,
                "제목", "본문", null
            );
            n.markRead();
            assertThat(n.isRead()).isTrue();
            assertThat(n.isUnread()).isFalse();
        }

        @Test
        @DisplayName("Edge: 이미 읽음 상태인 알림을 다시 읽음 처리하면 멱등하게 동작한다")
        void edge_markRead_idempotent() {
            Notification n = Notification.create(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), NotificationType.SYSTEM,
                "제목", "본문", null
            );
            n.markRead();
            n.markRead();  // 두 번 호출해도 예외 없음
            assertThat(n.isRead()).isTrue();
        }
    }
}
