package kr.echoturtle.monolithicapp.notification.infrastructure.websocket;

import kr.echoturtle.monolithicapp.notification.event.NotificationCreatedEvent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import java.time.OffsetDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;

/**
 * {@link NotificationWebSocketBroadcaster} 단위 테스트.
 *
 * <p>비동기 executor 설정 및 WebSocket 전송 동작을 검증한다.</p>
 *
 * @since 2026-05-08
 */
@ExtendWith(MockitoExtension.class)
class NotificationWebSocketBroadcasterTest {

    @Mock
    private SimpMessagingTemplate messagingTemplate;

    @InjectMocks
    private NotificationWebSocketBroadcaster broadcaster;

    @Nested
    @DisplayName("onNotificationCreated")
    class OnNotificationCreated {

        @Test
        @DisplayName("이벤트 수신 시 해당 사용자의 WebSocket 채널로 메시지를 전송한다")
        void sendsMessageToUserDestination() {
            // given
            final UUID userId = UUID.randomUUID();
            final UUID notificationId = UUID.randomUUID();
            final NotificationCreatedEvent event = buildEvent(userId, notificationId);

            // when
            broadcaster.onNotificationCreated(event);

            // then
            then(messagingTemplate).should()
                    .convertAndSendToUser(eq(userId.toString()), eq("/queue/notifications"), any());
        }

        @Test
        @DisplayName("WebSocket 전송 중 예외가 발생해도 외부로 전파되지 않는다")
        void suppressesExceptionOnSendFailure() {
            // given
            final UUID userId = UUID.randomUUID();
            final UUID notificationId = UUID.randomUUID();
            final NotificationCreatedEvent event = buildEvent(userId, notificationId);

            willThrow(new RuntimeException("WebSocket 연결 끊김"))
                    .given(messagingTemplate)
                    .convertAndSendToUser(any(), any(), any());

            // when / then
            assertThatCode(() -> broadcaster.onNotificationCreated(event))
                    .doesNotThrowAnyException();
        }

        @Test
        @DisplayName("@Async 어노테이션에 선언된 executor 이름이 notificationCreationExecutor 이다")
        void asyncAnnotationReferencesNotificationCreationExecutor() throws NoSuchMethodException {
            // given
            final var method = NotificationWebSocketBroadcaster.class
                    .getMethod("onNotificationCreated", NotificationCreatedEvent.class);
            final var async = method.getAnnotation(org.springframework.scheduling.annotation.Async.class);

            // then
            org.assertj.core.api.Assertions.assertThat(async).isNotNull();
            org.assertj.core.api.Assertions.assertThat(async.value())
                    .isEqualTo("notificationCreationExecutor");
        }

        private NotificationCreatedEvent buildEvent(final UUID userId, final UUID notificationId) {
            return new NotificationCreatedEvent(
                    notificationId,
                    userId,
                    "RAID_START",
                    "레이드 시작",
                    "레이드가 시작되었습니다.",
                    null,
                    null,
                    OffsetDateTime.now(),
                    null,
                    null
            );
        }
    }
}
