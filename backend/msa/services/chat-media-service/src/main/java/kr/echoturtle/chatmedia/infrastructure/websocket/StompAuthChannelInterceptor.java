package kr.echoturtle.chatmedia.infrastructure.websocket;

import kr.echoturtle.chatmedia.infrastructure.security.JwtClaims;
import kr.echoturtle.chatmedia.infrastructure.security.JwtTokenValidator;
import kr.echoturtle.common.security.UserAuthentication;
import kr.echoturtle.common.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessagingException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Objects;

/**
 * STOMP CONNECT 프레임에서 JWT 를 검증하고 Principal 을 설정하는 채널 인터셉터.
 *
 * <p>WebSocket 은 HTTP 와 달리 연결 수립 이후 동일 세션을 계속 사용한다.
 * 따라서 매 메시지가 아닌 <b>CONNECT 프레임 단 한 번</b>에서만 JWT 를 검증하며,
 * 이후 프레임은 이미 설정된 Principal 을 그대로 신뢰한다.</p>
 *
 * <p>Authorization 헤더는 HTTP 헤더가 아닌 <b>STOMP 프레임 헤더</b>에서 추출한다.
 * 클라이언트는 STOMP CONNECT 프레임 헤더에 {@code Authorization: Bearer <jwt>} 를 포함해야 한다.</p>
 *
 * <p>검증 실패 시 {@link MessagingException} 을 던져 CONNECT 를 거부한다.</p>
 *
 * @since 2026-05-19
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class StompAuthChannelInterceptor implements ChannelInterceptor {

    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtTokenValidator jwtTokenValidator;

    /**
     * STOMP CONNECT 프레임 수신 시 Authorization 헤더의 JWT 를 검증하고
     * {@link UserAuthentication} 을 STOMP 세션 Principal 로 설정한다.
     *
     * <p>CONNECT 이외의 프레임은 검증 없이 통과한다.
     * Authorization 헤더가 없거나 Bearer 형식이 아닌 경우 즉시 CONNECT 를 거부한다.</p>
     *
     * @param message 수신된 STOMP 메시지
     * @param channel 메시지 채널
     * @return 검증 완료 후 Principal 이 설정된 메시지 (CONNECT 외에는 원본 그대로)
     * @throws MessagingException Authorization 헤더 미존재, Bearer 형식 오류, JWT 서명/만료/issuer/audience 오류 시
     */
    @Override
    public Message<?> preSend(final Message<?> message, final MessageChannel channel) {
        final StompHeaderAccessor accessor =
                MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);

        if (accessor == null || !StompCommand.CONNECT.equals(accessor.getCommand())) {
            return message;
        }

        final String authHeader = extractAuthorizationHeader(accessor);
        final String token = extractBearerToken(authHeader);

        try {
            final JwtClaims claims = this.jwtTokenValidator.validateAccess(token);
            final UserPrincipal principal = new UserPrincipal(
                    claims.sub(),
                    claims.role(),
                    claims.accountState(),
                    claims.guestId()
            );
            accessor.setUser(new UserAuthentication(principal));
            log.debug("STOMP CONNECT 인증 성공 — userId={}", claims.sub());
        } catch (final MessagingException e) {
            log.warn("STOMP CONNECT 인증 실패 — {}", e.getMessage());
            throw e;
        }

        return message;
    }

    /**
     * STOMP 프레임 헤더에서 Authorization 값을 추출한다.
     *
     * <p>헤더가 없거나 비어 있으면 CONNECT 를 즉시 거부한다.</p>
     *
     * @param accessor STOMP 헤더 접근자
     * @return Authorization 헤더 값
     * @throws MessagingException Authorization 헤더가 없는 경우
     */
    private String extractAuthorizationHeader(final StompHeaderAccessor accessor) {
        final List<String> authorization = accessor.getNativeHeader("Authorization");
        if (authorization == null || authorization.isEmpty()) {
            throw new MessagingException("STOMP CONNECT Authorization 헤더가 없습니다");
        }
        final String header = authorization.get(0);
        if (header == null || header.isBlank()) {
            throw new MessagingException("STOMP CONNECT Authorization 헤더가 비어 있습니다");
        }
        return header;
    }

    /**
     * Authorization 헤더에서 Bearer 토큰 문자열을 추출한다.
     *
     * <p>{@code Bearer } 접두사가 없으면 CONNECT 를 거부한다.</p>
     *
     * @param authHeader Authorization 헤더 원문
     * @return JWT 토큰 문자열 (Bearer 접두사 제거)
     * @throws MessagingException Bearer 형식이 아닌 경우
     */
    private String extractBearerToken(final String authHeader) {
        Objects.requireNonNull(authHeader, "authHeader 는 null 일 수 없습니다");
        if (!authHeader.startsWith(BEARER_PREFIX)) {
            throw new MessagingException("Authorization 헤더가 Bearer 형식이 아닙니다");
        }
        return authHeader.substring(BEARER_PREFIX.length());
    }
}
