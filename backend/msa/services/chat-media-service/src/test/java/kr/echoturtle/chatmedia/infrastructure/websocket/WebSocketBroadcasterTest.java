package kr.echoturtle.chatmedia.infrastructure.websocket;

import kr.echoturtle.chatmedia.api.dto.ChatMessageResponse;
import kr.echoturtle.chatmedia.event.ChatMessageSentEvent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verify;

/**
 * WebSocketBroadcaster 단위 테스트.
 *
 * <p>테스트 비율: Happy 40 : Edge 30 : Negative 30</p>
 *
 * @since 2026-05-19
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("WebSocketBroadcaster")
class WebSocketBroadcasterTest {

    @Mock
    private SimpMessagingTemplate messagingTemplate;

    @InjectMocks
    private WebSocketBroadcaster broadcaster;

    // ─────────────────────────────────────────────────────────────────
    // Happy Path
    // ─────────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy Path")
    class HappyPath {

        @Test
        @DisplayName("이벤트 수신 → 올바른 destination 으로 convertAndSend 호출")
        void onChatMessageSent_event_callsConvertAndSend() {
            // Given
            final UUID raidId = UUID.randomUUID();
            final ChatMessageSentEvent event = buildEvent(raidId);

            // When
            broadcaster.onChatMessageSent(event);

            // Then
            verify(messagingTemplate).convertAndSend(
                    eq("/topic/raids/" + raidId + "/messages"),
                    any(ChatMessageResponse.class)
            );
        }

        @Test
        @DisplayName("이벤트 수신 → payload 의 messageId / raidId / senderId 정합")
        void onChatMessageSent_event_payloadFieldsMatchEvent() {
            // Given
            final UUID raidId = UUID.randomUUID();
            final UUID senderId = UUID.randomUUID();
            final String messageId = UUID.randomUUID().toString();
            final Instant sentAt = Instant.now();
            final ChatMessageSentEvent event = new ChatMessageSentEvent(
                    messageId, raidId, senderId, "닉네임", null, "테스트 메시지", sentAt);

            final ArgumentCaptor<ChatMessageResponse> captor =
                    ArgumentCaptor.forClass(ChatMessageResponse.class);

            // When
            broadcaster.onChatMessageSent(event);

            // Then
            verify(messagingTemplate).convertAndSend(any(String.class), captor.capture());
            final ChatMessageResponse payload = captor.getValue();
            assertThat(payload.messageId()).isEqualTo(messageId);
            assertThat(payload.raidId()).isEqualTo(raidId);
            assertThat(payload.senderId()).isEqualTo(senderId);
            assertThat(payload.content()).isEqualTo("테스트 메시지");
            assertThat(payload.sentAt()).isEqualTo(sentAt);
        }
    }

    // ─────────────────────────────────────────────────────────────────
    // Edge Case
    // ─────────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge Case")
    class EdgeCase {

        @Test
        @DisplayName("senderNickname null 인 이벤트 → payload null nickname 허용")
        void onChatMessageSent_nullNickname_payloadNicknameNull() {
            // Given
            final ChatMessageSentEvent event = new ChatMessageSentEvent(
                    UUID.randomUUID().toString(), UUID.randomUUID(), UUID.randomUUID(),
                    null, null, "내용", Instant.now());

            final ArgumentCaptor<ChatMessageResponse> captor =
                    ArgumentCaptor.forClass(ChatMessageResponse.class);

            // When
            broadcaster.onChatMessageSent(event);

            // Then
            verify(messagingTemplate).convertAndSend(any(String.class), captor.capture());
            assertThat(captor.getValue().senderNickname()).isNull();
        }
    }

    // ─────────────────────────────────────────────────────────────────
    // Negative Case
    // ─────────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative Case")
    class NegativeCase {

        @Test
        @DisplayName("convertAndSend 예외 → warn 로그만, 예외 전파 안 함 (at-most-once)")
        void onChatMessageSent_convertAndSendThrows_noExceptionPropagation() {
            // Given
            final ChatMessageSentEvent event = buildEvent(UUID.randomUUID());
            willThrow(new RuntimeException("broker down"))
                    .given(messagingTemplate)
                    .convertAndSend(any(String.class), any(ChatMessageResponse.class));

            // When & Then: 예외가 전파되지 않아야 한다
            assertThatCode(() -> broadcaster.onChatMessageSent(event))
                    .doesNotThrowAnyException();
        }
    }

    private ChatMessageSentEvent buildEvent(final UUID raidId) {
        return new ChatMessageSentEvent(
                UUID.randomUUID().toString(),
                raidId,
                UUID.randomUUID(),
                "테스터",
                null,
                "테스트 메시지",
                Instant.now()
        );
    }
}
