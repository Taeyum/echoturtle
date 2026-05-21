package kr.echoturtle.chatmedia.api;

import kr.echoturtle.chatmedia.api.dto.ChatMessageRequest;
import kr.echoturtle.chatmedia.api.dto.ChatMessageResponse;
import kr.echoturtle.chatmedia.application.ChatMessageQueryService;
import kr.echoturtle.chatmedia.application.ChatMessageService;
import kr.echoturtle.chatmedia.domain.ChatMessage;
import kr.echoturtle.chatmedia.infrastructure.projection.UploaderProfileSnapshot;
import kr.echoturtle.chatmedia.infrastructure.projection.UserServiceInternalClient;
import kr.echoturtle.common.security.UserPrincipal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

/**
 * 기존 POST /messages endpoint 의 Deprecation/Sunset/Link 헤더 부착 테스트.
 *
 * @since 2026-05-18
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("ChatMessageController.send deprecated header")
class ChatMessageDeprecatedHeaderTest {

    @Mock
    private ChatMessageService chatMessageService;

    @Mock
    private ChatMessageQueryService chatMessageQueryService;

    @Mock
    private UserServiceInternalClient userServiceInternalClient;

    @InjectMocks
    private ChatMessageController controller;

    @Test
    @DisplayName("기존 POST /messages 호출 시 Deprecation/Sunset/Link 헤더가 응답에 포함된다")
    void send_legacyEndpoint_hasDeprecatedHeaders() {
        // Given
        final UUID raidId = UUID.randomUUID();
        final UUID userId = UUID.randomUUID();
        final UserPrincipal principal = new UserPrincipal(userId, "USER", "ACTIVE", null);
        final ChatMessageRequest req = new ChatMessageRequest(raidId, "레거시 메시지");
        final UploaderProfileSnapshot snapshot = new UploaderProfileSnapshot(userId, "테스터", null, 0L);
        given(userServiceInternalClient.findAllByIdIn(List.of(userId))).willReturn(List.of(snapshot));
        final ChatMessage saved = ChatMessage.create(
                UUID.randomUUID().toString(), raidId, userId, "테스터", "레거시 메시지");
        given(chatMessageService.send(raidId, userId, "테스터", "레거시 메시지")).willReturn(saved);

        // When
        final ResponseEntity<ChatMessageResponse> response = controller.send(req, principal);

        // Then
        final HttpHeaders headers = response.getHeaders();
        assertThat(headers.getFirst("Deprecation")).isEqualTo("true");
        assertThat(headers.getFirst("Sunset")).isEqualTo("Tue, 18 Aug 2026 00:00:00 GMT");
        assertThat(headers.getFirst("Link"))
                .contains("/api/v1/chat/raids/")
                .contains("/messages")
                .contains("rel=\"successor-version\"");
    }
}
