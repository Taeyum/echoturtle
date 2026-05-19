package kr.echoturtle.chatmedia.infrastructure.websocket;

import kr.echoturtle.chatmedia.infrastructure.security.JwtClaims;
import kr.echoturtle.chatmedia.infrastructure.security.JwtTokenValidator;
import kr.echoturtle.common.security.UserAuthentication;
import kr.echoturtle.common.security.UserPrincipal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessagingException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

/**
 * StompAuthChannelInterceptor 단위 테스트.
 *
 * <p>테스트 비율: Happy 40 : Edge 30 : Negative 30</p>
 *
 * @since 2026-05-19
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("StompAuthChannelInterceptor")
class StompAuthChannelInterceptorTest {

    @Mock
    private JwtTokenValidator jwtTokenValidator;

    @InjectMocks
    private StompAuthChannelInterceptor interceptor;

    private MessageChannel mockChannel;

    @BeforeEach
    void setUp() {
        this.mockChannel = org.mockito.Mockito.mock(MessageChannel.class);
    }

    // ─────────────────────────────────────────────────────────────────
    // Happy Path
    // ─────────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy Path")
    class HappyPath {

        @Test
        @DisplayName("CONNECT + 유효 Bearer → Principal 설정된 메시지 반환")
        void preSend_connectValidBearer_setPrincipal() {
            // Given
            final UUID userId = UUID.randomUUID();
            final JwtClaims claims = new JwtClaims(
                    userId, UUID.randomUUID(),
                    Instant.now(), Instant.now().plusSeconds(3600),
                    "USER", "ACTIVE", null, "kid-1");
            given(jwtTokenValidator.validateAccess("valid.jwt.token")).willReturn(claims);

            final Message<?> msg = buildConnectMessage("Bearer valid.jwt.token");

            // When
            final Message<?> result = interceptor.preSend(msg, mockChannel);

            // Then
            final StompHeaderAccessor resultAccessor =
                    StompHeaderAccessor.wrap(result);
            assertThat(resultAccessor.getUser()).isInstanceOf(UserAuthentication.class);
            final UserAuthentication auth = (UserAuthentication) resultAccessor.getUser();
            assertThat(((UserPrincipal) auth.getPrincipal()).userId()).isEqualTo(userId);
        }

        @Test
        @DisplayName("CONNECT + guestId 있는 JWT → guestId principal 에 포함")
        void preSend_connectWithGuestId_principalContainsGuestId() {
            // Given
            final UUID userId = UUID.randomUUID();
            final UUID guestId = UUID.randomUUID();
            final JwtClaims claims = new JwtClaims(
                    userId, UUID.randomUUID(),
                    Instant.now(), Instant.now().plusSeconds(3600),
                    "USER", "ACTIVE", guestId, "kid-1");
            given(jwtTokenValidator.validateAccess("guest.jwt.token")).willReturn(claims);

            final Message<?> msg = buildConnectMessage("Bearer guest.jwt.token");

            // When
            final Message<?> result = interceptor.preSend(msg, mockChannel);

            // Then
            final StompHeaderAccessor accessor = StompHeaderAccessor.wrap(result);
            final UserAuthentication auth = (UserAuthentication) accessor.getUser();
            assertThat(((UserPrincipal) auth.getPrincipal()).guestId()).isEqualTo(guestId);
        }
    }

    // ─────────────────────────────────────────────────────────────────
    // Edge Case
    // ─────────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge Case")
    class EdgeCase {

        @Test
        @DisplayName("SUBSCRIBE 프레임 → 검증 없이 원본 메시지 그대로 통과")
        void preSend_subscribeFrame_passThroughWithoutValidation() {
            // Given
            final Message<?> msg = buildFrameMessage(StompCommand.SUBSCRIBE);

            // When
            final Message<?> result = interceptor.preSend(msg, mockChannel);

            // Then: 같은 메시지 반환 + jwtTokenValidator 미호출
            assertThat(result).isSameAs(msg);
            org.mockito.Mockito.verifyNoInteractions(jwtTokenValidator);
        }

        @Test
        @DisplayName("SEND 프레임 → 검증 없이 원본 메시지 그대로 통과")
        void preSend_sendFrame_passThroughWithoutValidation() {
            // Given
            final Message<?> msg = buildFrameMessage(StompCommand.SEND);

            // When
            final Message<?> result = interceptor.preSend(msg, mockChannel);

            // Then
            assertThat(result).isSameAs(msg);
            org.mockito.Mockito.verifyNoInteractions(jwtTokenValidator);
        }

        @Test
        @DisplayName("DISCONNECT 프레임 → 검증 없이 원본 메시지 그대로 통과")
        void preSend_disconnectFrame_passThroughWithoutValidation() {
            // Given
            final Message<?> msg = buildFrameMessage(StompCommand.DISCONNECT);

            // When
            final Message<?> result = interceptor.preSend(msg, mockChannel);

            // Then
            assertThat(result).isSameAs(msg);
        }
    }

    // ─────────────────────────────────────────────────────────────────
    // Negative Case
    // ─────────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative Case")
    class NegativeCase {

        @Test
        @DisplayName("CONNECT + Authorization 헤더 없음 → MessagingException")
        void preSend_connectNoAuthHeader_throwsMessagingException() {
            // Given: Authorization 헤더 없는 CONNECT
            final StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
            accessor.setLeaveMutable(true);
            final Message<?> msg = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

            // When & Then
            assertThatThrownBy(() -> interceptor.preSend(msg, mockChannel))
                    .isInstanceOf(MessagingException.class)
                    .hasMessageContaining("Authorization");
        }

        @Test
        @DisplayName("CONNECT + Authorization 헤더 Bearer 형식 아님 → MessagingException")
        void preSend_connectNonBearerHeader_throwsMessagingException() {
            // Given
            final Message<?> msg = buildConnectMessage("Basic dXNlcjpwYXNz");

            // When & Then
            assertThatThrownBy(() -> interceptor.preSend(msg, mockChannel))
                    .isInstanceOf(MessagingException.class)
                    .hasMessageContaining("Bearer");
        }

        @Test
        @DisplayName("CONNECT + JwtTokenValidator 검증 실패 → MessagingException 재throw")
        void preSend_connectJwtValidationFails_throwsMessagingException() {
            // Given
            given(jwtTokenValidator.validateAccess("invalid.token"))
                    .willThrow(new MessagingException("JWT 가 만료되었습니다"));

            final Message<?> msg = buildConnectMessage("Bearer invalid.token");

            // When & Then
            assertThatThrownBy(() -> interceptor.preSend(msg, mockChannel))
                    .isInstanceOf(MessagingException.class)
                    .hasMessageContaining("만료");
        }

        @Test
        @DisplayName("CONNECT + Bearer 접두사 뒤 토큰 없음 → validateAccess 빈 문자열 호출")
        void preSend_connectEmptyTokenAfterBearer_passesEmptyToValidator() {
            // Given: "Bearer " 뒤 빈 문자열 → validator 는 MessagingException throw
            given(jwtTokenValidator.validateAccess(""))
                    .willThrow(new MessagingException("JWT 토큰 파싱 실패"));

            final Message<?> msg = buildConnectMessage("Bearer ");

            // When & Then
            assertThatThrownBy(() -> interceptor.preSend(msg, mockChannel))
                    .isInstanceOf(MessagingException.class);
        }
    }

    // ─── 헬퍼 ──────────────────────────────────────────────────────────

    private Message<?> buildConnectMessage(final String authorizationHeader) {
        final StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        accessor.addNativeHeader("Authorization", authorizationHeader);
        accessor.setLeaveMutable(true);
        return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
    }

    private Message<?> buildFrameMessage(final StompCommand command) {
        final StompHeaderAccessor accessor = StompHeaderAccessor.create(command);
        accessor.setLeaveMutable(true);
        return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
    }
}
