package kr.echoturtle.chatmedia.api;

import kr.echoturtle.chatmedia.api.dto.ChatMessageResponse;
import kr.echoturtle.chatmedia.api.dto.SendMessageRequest;
import kr.echoturtle.chatmedia.application.ChatMessageService;
import kr.echoturtle.chatmedia.domain.ChatMessage;
import kr.echoturtle.chatmedia.error.ChatMediaErrorCode;
import kr.echoturtle.common.security.GuestPrincipal;
import kr.echoturtle.common.security.UserPrincipal;
import kr.echoturtle.common.web.BusinessException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

/**
 * ChatMessageController.sendByRaid 단위 테스트.
 *
 * <p>테스트 비율: Happy 40 : Edge 30 : Negative 30</p>
 *
 * @since 2026-05-18
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("ChatMessageController.sendByRaid")
class ChatMessageControllerSendByRaidTest {

    @Mock
    private ChatMessageService chatMessageService;

    @InjectMocks
    private ChatMessageController controller;

    // ─────────────────────────────────────────────────────────────────
    // Happy Path
    // ─────────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy Path")
    class HappyPath {

        @Test
        @DisplayName("USER JWT + valid body → 201 Created + ChatMessageResponse 반환")
        void sendByRaid_userWithValidBody_returns201() {
            // Given
            final UUID raidId = UUID.randomUUID();
            final UUID userId = UUID.randomUUID();
            final UserPrincipal principal = new UserPrincipal(userId, "USER", "ACTIVE", null);
            final SendMessageRequest req = new SendMessageRequest("안녕하세요!");
            final ChatMessage saved = buildMessage(UUID.randomUUID().toString(), raidId, userId, "안녕하세요!");
            given(chatMessageService.send(raidId, userId, null, "안녕하세요!")).willReturn(saved);

            // When
            final ResponseEntity<ChatMessageResponse> response =
                    controller.sendByRaid(raidId, req, principal);

            // Then
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
            assertThat(response.getBody()).isNotNull();
            assertThat(response.getBody().content()).isEqualTo("안녕하세요!");
            assertThat(response.getBody().raidId()).isEqualTo(raidId);
            assertThat(response.getBody().senderId()).isEqualTo(userId);
        }
    }

    // ─────────────────────────────────────────────────────────────────
    // Edge Case
    // ─────────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge Case")
    class EdgeCase {

        @Test
        @DisplayName("content 정확히 500자 — 201 Created 반환")
        void sendByRaid_content500Chars_returns201() {
            // Given
            final UUID raidId = UUID.randomUUID();
            final UUID userId = UUID.randomUUID();
            final UserPrincipal principal = new UserPrincipal(userId, "USER", "ACTIVE", null);
            final String content = "a".repeat(500);
            final SendMessageRequest req = new SendMessageRequest(content);
            final ChatMessage saved = buildMessage(UUID.randomUUID().toString(), raidId, userId, content);
            given(chatMessageService.send(raidId, userId, null, content)).willReturn(saved);

            // When
            final ResponseEntity<ChatMessageResponse> response =
                    controller.sendByRaid(raidId, req, principal);

            // Then
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        }
    }

    // ─────────────────────────────────────────────────────────────────
    // Negative Case
    // ─────────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative Case")
    class NegativeCase {

        @Test
        @DisplayName("GuestPrincipal → CHAT_GUEST_NOT_ALLOWED BusinessException 발생")
        void sendByRaid_guestPrincipal_throwsChatGuestNotAllowed() {
            // Given
            final UUID raidId = UUID.randomUUID();
            final UUID guestId = UUID.randomUUID();
            final GuestPrincipal guestPrincipal = new GuestPrincipal(guestId, guestId);
            final SendMessageRequest req = new SendMessageRequest("안녕하세요!");

            // When & Then
            assertThatThrownBy(() -> controller.sendByRaid(raidId, req, guestPrincipal))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(
                            ((BusinessException) ex).getErrorCode())
                            .isEqualTo(ChatMediaErrorCode.CHAT_GUEST_NOT_ALLOWED));
        }

        @Test
        @DisplayName("anonymous (null principal) → CHAT_GUEST_NOT_ALLOWED BusinessException 발생")
        void sendByRaid_nullPrincipal_throwsChatGuestNotAllowed() {
            // Given
            final UUID raidId = UUID.randomUUID();
            final SendMessageRequest req = new SendMessageRequest("안녕하세요!");

            // When & Then
            assertThatThrownBy(() -> controller.sendByRaid(raidId, req, null))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(
                            ((BusinessException) ex).getErrorCode())
                            .isEqualTo(ChatMediaErrorCode.CHAT_GUEST_NOT_ALLOWED));
        }
    }

    private ChatMessage buildMessage(
            final String id,
            final UUID raidId,
            final UUID senderId,
            final String content
    ) {
        return ChatMessage.create(id, raidId, senderId, null, content);
    }
}
