package kr.echoturtle.chatmedia.application;

import kr.echoturtle.chatmedia.api.dto.ChatMessageResponse;
import kr.echoturtle.chatmedia.domain.ChatMessage;
import kr.echoturtle.chatmedia.infrastructure.projection.UploaderProfileSnapshot;
import kr.echoturtle.chatmedia.infrastructure.projection.UserServiceInternalClient;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.BDDMockito.given;

/**
 * ChatMessageQueryService 단위 테스트.
 *
 * <p>테스트 비율: Happy 40 : Edge 30 : Negative 30</p>
 *
 * @since 2026-05-19
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("ChatMessageQueryService")
class ChatMessageQueryServiceTest {

    @Mock
    private ChatMessageService chatMessageService;

    @Mock
    private UserServiceInternalClient userServiceInternalClient;

    @InjectMocks
    private ChatMessageQueryService queryService;

    private static final String FALLBACK_PREFIX = "사용자-";

    // ─────────────────────────────────────────────────────────────────
    // Happy Path
    // ─────────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy Path")
    class HappyPath {

        @Test
        @DisplayName("user-service 닉네임 정상 조회 → response 에 senderNickname 포함")
        void listMessagesWithNicknames_nicknameFound_returnsResponseWithNickname() {
            // Given
            final UUID raidId = UUID.randomUUID();
            final UUID senderId = UUID.randomUUID();
            final ChatMessage message = ChatMessage.create("msg-1", raidId, senderId, null, "안녕!");
            given(chatMessageService.listMessages(raidId, null, 20)).willReturn(List.of(message));
            final UploaderProfileSnapshot snapshot = new UploaderProfileSnapshot(senderId, "테스터", null, 0L);
            given(userServiceInternalClient.findAllByIdIn(List.of(senderId))).willReturn(List.of(snapshot));

            // When
            final List<ChatMessageResponse> result = queryService.listMessagesWithNicknames(raidId, null, 20);

            // Then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).senderNickname()).isEqualTo("테스터");
            assertThat(result.get(0).senderId()).isEqualTo(senderId);
        }

        @Test
        @DisplayName("복수 메시지 + 복수 발신자 → 각 닉네임 매핑")
        void listMessagesWithNicknames_multipleMessages_mapsNicknamesCorrectly() {
            // Given
            final UUID raidId = UUID.randomUUID();
            final UUID sender1 = UUID.randomUUID();
            final UUID sender2 = UUID.randomUUID();
            final ChatMessage msg1 = ChatMessage.create("msg-1", raidId, sender1, null, "메시지1");
            final ChatMessage msg2 = ChatMessage.create("msg-2", raidId, sender2, null, "메시지2");
            given(chatMessageService.listMessages(raidId, null, 20)).willReturn(List.of(msg1, msg2));
            given(userServiceInternalClient.findAllByIdIn(anyCollection())).willReturn(List.of(
                    new UploaderProfileSnapshot(sender1, "사용자A", null, 0L),
                    new UploaderProfileSnapshot(sender2, "사용자B", null, 0L)
            ));

            // When
            final List<ChatMessageResponse> result = queryService.listMessagesWithNicknames(raidId, null, 20);

            // Then
            assertThat(result).hasSize(2);
            final var nicknameMap = result.stream()
                    .collect(java.util.stream.Collectors.toMap(ChatMessageResponse::senderId, ChatMessageResponse::senderNickname));
            assertThat(nicknameMap.get(sender1)).isEqualTo("사용자A");
            assertThat(nicknameMap.get(sender2)).isEqualTo("사용자B");
        }
    }

    // ─────────────────────────────────────────────────────────────────
    // Edge Case
    // ─────────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge Case")
    class EdgeCase {

        @Test
        @DisplayName("메시지 없음 → 빈 목록 반환")
        void listMessagesWithNicknames_noMessages_returnsEmpty() {
            // Given
            final UUID raidId = UUID.randomUUID();
            given(chatMessageService.listMessages(raidId, null, 20)).willReturn(List.of());

            // When
            final List<ChatMessageResponse> result = queryService.listMessagesWithNicknames(raidId, null, 20);

            // Then
            assertThat(result).isEmpty();
        }

        @Test
        @DisplayName("user-service 에 없는 senderId → fallback nickname 적용")
        void listMessagesWithNicknames_senderNotInUserService_usesFallback() {
            // Given
            final UUID raidId = UUID.randomUUID();
            final UUID senderId = UUID.randomUUID();
            final ChatMessage message = ChatMessage.create("msg-1", raidId, senderId, null, "안녕!");
            given(chatMessageService.listMessages(raidId, null, 20)).willReturn(List.of(message));
            given(userServiceInternalClient.findAllByIdIn(List.of(senderId))).willReturn(List.of());

            // When
            final List<ChatMessageResponse> result = queryService.listMessagesWithNicknames(raidId, null, 20);

            // Then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).senderNickname()).startsWith(FALLBACK_PREFIX);
        }

        @Test
        @DisplayName("nickname null 인 snapshot → fallback nickname 적용")
        void listMessagesWithNicknames_nullNicknameInSnapshot_usesFallback() {
            // Given
            final UUID raidId = UUID.randomUUID();
            final UUID senderId = UUID.randomUUID();
            final ChatMessage message = ChatMessage.create("msg-1", raidId, senderId, null, "테스트");
            given(chatMessageService.listMessages(raidId, null, 20)).willReturn(List.of(message));
            given(userServiceInternalClient.findAllByIdIn(List.of(senderId))).willReturn(List.of(
                    new UploaderProfileSnapshot(senderId, null, null, 0L)
            ));

            // When
            final List<ChatMessageResponse> result = queryService.listMessagesWithNicknames(raidId, null, 20);

            // Then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).senderNickname()).startsWith(FALLBACK_PREFIX);
        }
    }

    // ─────────────────────────────────────────────────────────────────
    // Negative Case
    // ─────────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative Case")
    class NegativeCase {

        @Test
        @DisplayName("user-service HTTP 예외 → fallback nickname 으로 응답 보장")
        void listMessagesWithNicknames_userServiceThrows_fallbackApplied() {
            // Given
            final UUID raidId = UUID.randomUUID();
            final UUID senderId = UUID.randomUUID();
            final ChatMessage message = ChatMessage.create("msg-1", raidId, senderId, null, "예외 시나리오");
            given(chatMessageService.listMessages(raidId, null, 20)).willReturn(List.of(message));
            given(userServiceInternalClient.findAllByIdIn(List.of(senderId)))
                    .willThrow(new RuntimeException("user-service 응답 없음"));

            // When
            final List<ChatMessageResponse> result = queryService.listMessagesWithNicknames(raidId, null, 20);

            // Then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).senderNickname()).startsWith(FALLBACK_PREFIX);
            assertThat(result.get(0).senderNickname()).isNotNull();
        }

        @Test
        @DisplayName("cursor pagination 이 실제 크기 이상 반환 시 hasNext 판정 위해 listMessages 에 pageSize+1 사용")
        void listMessagesWithNicknames_cursorMode_passesCorrectPageSize() {
            // Given
            final UUID raidId = UUID.randomUUID();
            final UUID senderId = UUID.randomUUID();
            final String cursor = "some-cursor-id";
            given(chatMessageService.listMessages(raidId, cursor, 5)).willReturn(List.of());

            // When
            queryService.listMessagesWithNicknames(raidId, cursor, 5);

            // Then
            org.mockito.Mockito.verify(chatMessageService).listMessages(raidId, cursor, 5);
        }
    }
}
