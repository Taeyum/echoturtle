package kr.echoturtle.monolithicapp.chatmedia.api;

import kr.echoturtle.monolithicapp.auth.infrastructure.security.FetchMetadataCsrfFilter;
import kr.echoturtle.monolithicapp.common.security.ExpireRefreshCookieProvider;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.GuestSessionFilter;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.JwtAuthFilter;
import kr.echoturtle.monolithicapp.chatmedia.api.dto.ChatMessageCursorResponse;
import kr.echoturtle.monolithicapp.chatmedia.api.dto.ChatMessageResponse;
import kr.echoturtle.monolithicapp.chatmedia.application.ChatMessageService;
import kr.echoturtle.monolithicapp.common.api.GlobalExceptionHandler;
import kr.echoturtle.monolithicapp.common.api.ProblemDetailFactory;
import kr.echoturtle.monolithicapp.common.config.ClockConfig;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@link ChatMessageController} GET 엔드포인트 contract 고정 테스트.
 *
 * <p>M1 exit: messageId / cursor / limit 필드 및 파라미터 처리를 고정한다.
 * M4 exit: senderNickname rename 이후 추가 예정 (TODO 주석으로 위임).</p>
 *
 * @since 2026-04-26
 */
@WebMvcTest(
        controllers = ChatMessageController.class,
        excludeFilters = {
                @ComponentScan.Filter(
                        type = FilterType.ASSIGNABLE_TYPE,
                        classes = {GuestSessionFilter.class, JwtAuthFilter.class, FetchMetadataCsrfFilter.class}
                )
        }
)
@AutoConfigureMockMvc(addFilters = false)
@Import({GlobalExceptionHandler.class, ProblemDetailFactory.class, ClockConfig.class, ProblemDetailFactory.class, ClockConfig.class})
class ChatMessageControllerContractTest {

    private static final String RAID_ID = "11111111-1111-1111-1111-111111111111";
    private static final String MESSAGE_ID = "01956b00-0000-7000-8000-000000000001";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ChatMessageService chatMessageService;

    @MockitoBean
    private ExpireRefreshCookieProvider expireRefreshCookieProvider;

    @Captor
    private ArgumentCaptor<Integer> limitCaptor;

    // ---------------------------------------------------------------------------
    // M1 exit — messageId 필드 contract
    // ---------------------------------------------------------------------------

    /**
     * messages[].messageId 응답 필드를 고정한다 — id 필드가 아님을 검증한다.
     */
    @Nested
    @DisplayName("messageId 응답 필드 contract (M1)")
    class MessageIdFieldContract {

        @Test
        @DisplayName("응답 messages[0].messageId 가 존재한다")
        void messageId_field_exists_in_response() throws Exception {
            // Given
            final ChatMessageResponse message = new ChatMessageResponse(
                    MESSAGE_ID,
                    UUID.fromString(RAID_ID),
                    UUID.randomUUID(),
                    "표시이름",
                    null,
                    "안녕하세요",
                    OffsetDateTime.now()
            );
            final ChatMessageCursorResponse stubResponse = new ChatMessageCursorResponse(
                    List.of(message), null, false
            );
            given(chatMessageService.listMessages(any(UUID.class), any(), anyInt()))
                    .willReturn(stubResponse);

            // When & Then
            mockMvc.perform(get("/api/v1/chat/raids/{raidId}/messages", RAID_ID))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.messages[0].messageId").value(MESSAGE_ID));
        }

        @Test
        @DisplayName("응답 messages[0].id 필드는 존재하지 않는다 — messageId 로 rename 고정")
        void id_field_must_not_exist_in_response() throws Exception {
            // Given
            final ChatMessageResponse message = new ChatMessageResponse(
                    MESSAGE_ID,
                    UUID.fromString(RAID_ID),
                    UUID.randomUUID(),
                    "표시이름",
                    null,
                    "안녕하세요",
                    OffsetDateTime.now()
            );
            final ChatMessageCursorResponse stubResponse = new ChatMessageCursorResponse(
                    List.of(message), null, false
            );
            given(chatMessageService.listMessages(any(UUID.class), any(), anyInt()))
                    .willReturn(stubResponse);

            // When & Then
            mockMvc.perform(get("/api/v1/chat/raids/{raidId}/messages", RAID_ID))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.messages[0].id").doesNotExist());
        }
    }

    // ---------------------------------------------------------------------------
    // M1 exit — cursor / limit query param contract
    // ---------------------------------------------------------------------------

    /**
     * cursor / limit 쿼리 파라미터가 Service 로 올바르게 전달되는지 고정한다.
     */
    @Nested
    @DisplayName("cursor / limit 쿼리 파라미터 contract (M1)")
    class CursorLimitParamContract {

        @Test
        @DisplayName("limit=10 으로 요청 시 Service 가 limit=10 으로 호출된다")
        void limit_param_is_passed_to_service_as_given() throws Exception {
            // Given
            final ChatMessageCursorResponse stubResponse = new ChatMessageCursorResponse(
                    List.of(), null, false
            );
            given(chatMessageService.listMessages(any(UUID.class), any(), anyInt()))
                    .willReturn(stubResponse);

            // When
            mockMvc.perform(get("/api/v1/chat/raids/{raidId}/messages", RAID_ID)
                            .param("cursor", "01956b00-0000-7000-8000-000000000001")
                            .param("limit", "10"))
                    .andExpect(status().isOk());

            // Then — Service 가 limit=10 으로 호출되었는지 ArgumentCaptor 로 검증
            verify(chatMessageService).listMessages(
                    eq(UUID.fromString(RAID_ID)),
                    eq("01956b00-0000-7000-8000-000000000001"),
                    limitCaptor.capture()
            );
            assertThat(limitCaptor.getValue()).isEqualTo(10);
        }

        @Test
        @DisplayName("cursor 없이 요청 시 Service 가 cursor=null 로 호출된다")
        void cursor_defaults_to_null_when_not_provided() throws Exception {
            // Given
            final ChatMessageCursorResponse stubResponse = new ChatMessageCursorResponse(
                    List.of(), null, false
            );
            given(chatMessageService.listMessages(any(UUID.class), any(), anyInt()))
                    .willReturn(stubResponse);

            // When
            mockMvc.perform(get("/api/v1/chat/raids/{raidId}/messages", RAID_ID))
                    .andExpect(status().isOk());

            // Then
            final ArgumentCaptor<String> cursorCaptor = ArgumentCaptor.forClass(String.class);
            verify(chatMessageService).listMessages(
                    eq(UUID.fromString(RAID_ID)),
                    cursorCaptor.capture(),
                    anyInt()
            );
            assertThat(cursorCaptor.getValue()).isNull();
        }
    }

    // ---------------------------------------------------------------------------
    // M1 exit — limit 경계값 검증 (Bean Validation)
    // ---------------------------------------------------------------------------

    /**
     * limit 파라미터 경계값 위반 시 400 Bad Request 를 반환하는지 고정한다.
     */
    @Nested
    @DisplayName("limit 경계값 Bean Validation contract (M1)")
    class LimitValidationContract {

        @Test
        @DisplayName("limit=0 으로 요청 시 400 Bad Request 를 반환한다")
        void limit_zero_returns_400() throws Exception {
            // When & Then
            mockMvc.perform(get("/api/v1/chat/raids/{raidId}/messages", RAID_ID)
                            .param("limit", "0"))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("limit=101 으로 요청 시 400 Bad Request 를 반환한다")
        void limit_over_max_returns_400() throws Exception {
            // When & Then
            mockMvc.perform(get("/api/v1/chat/raids/{raidId}/messages", RAID_ID)
                            .param("limit", "101"))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("limit=1 (최솟값) 요청 시 200 OK 를 반환한다")
        void limit_min_boundary_returns_200() throws Exception {
            // Given
            final ChatMessageCursorResponse stubResponse = new ChatMessageCursorResponse(
                    List.of(), null, false
            );
            given(chatMessageService.listMessages(any(UUID.class), any(), anyInt()))
                    .willReturn(stubResponse);

            // When & Then
            mockMvc.perform(get("/api/v1/chat/raids/{raidId}/messages", RAID_ID)
                            .param("limit", "1"))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("limit=100 (최댓값) 요청 시 200 OK 를 반환한다")
        void limit_max_boundary_returns_200() throws Exception {
            // Given
            final ChatMessageCursorResponse stubResponse = new ChatMessageCursorResponse(
                    List.of(), null, false
            );
            given(chatMessageService.listMessages(any(UUID.class), any(), anyInt()))
                    .willReturn(stubResponse);

            // When & Then
            mockMvc.perform(get("/api/v1/chat/raids/{raidId}/messages", RAID_ID)
                            .param("limit", "100"))
                    .andExpect(status().isOk());
        }
    }

    // ---------------------------------------------------------------------------
    // M4 exit — senderNickname rename contract
    // ---------------------------------------------------------------------------

    /**
     * senderNickname 필드가 응답에 존재하고, senderDisplayName 필드는 존재하지 않음을 고정한다.
     */
    @Nested
    @DisplayName("senderNickname 응답 필드 contract (M4)")
    class SenderNicknameFieldContract {

        @Test
        @DisplayName("응답 messages[0].senderNickname 이 존재한다")
        void sender_nickname_field_exists_in_response() throws Exception {
            // Given
            final ChatMessageResponse message = new ChatMessageResponse(
                    MESSAGE_ID,
                    UUID.fromString(RAID_ID),
                    UUID.randomUUID(),
                    "닉네임",
                    null,
                    "안녕하세요",
                    OffsetDateTime.now()
            );
            final ChatMessageCursorResponse stubResponse = new ChatMessageCursorResponse(
                    List.of(message), null, false
            );
            given(chatMessageService.listMessages(any(UUID.class), any(), anyInt()))
                    .willReturn(stubResponse);

            // When & Then
            mockMvc.perform(get("/api/v1/chat/raids/{raidId}/messages", RAID_ID))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.messages[0].senderNickname").value("닉네임"));
        }

        @Test
        @DisplayName("응답 messages[0].senderDisplayName 필드는 존재하지 않는다")
        void sender_display_name_field_must_not_exist_in_response() throws Exception {
            // Given
            final ChatMessageResponse message = new ChatMessageResponse(
                    MESSAGE_ID,
                    UUID.fromString(RAID_ID),
                    UUID.randomUUID(),
                    "닉네임",
                    null,
                    "안녕하세요",
                    OffsetDateTime.now()
            );
            final ChatMessageCursorResponse stubResponse = new ChatMessageCursorResponse(
                    List.of(message), null, false
            );
            given(chatMessageService.listMessages(any(UUID.class), any(), anyInt()))
                    .willReturn(stubResponse);

            // When & Then
            mockMvc.perform(get("/api/v1/chat/raids/{raidId}/messages", RAID_ID))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.messages[0].senderDisplayName").doesNotExist());
        }
    }
    // ---------------------------------------------------------------------------
}
