package kr.echoturtle.chatmedia.infrastructure.websocket;

import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

/**
 * STOMP over WebSocket 엔드포인트 및 메시지 브로커 설정.
 *
 * <p>클라이언트는 {@code /ws/chat} 에 연결(SockJS 폴백 포함)하고
 * {@code /topic/raids/{raidId}/messages} 를 구독하여 실시간 채팅 메시지를 수신한다.
 * 메시지 발행 시 클라이언트는 {@code /app/...} 접두사를 사용한다.</p>
 *
 * <p>CONNECT 프레임 인증은 {@link StompAuthChannelInterceptor} 에서 수행되며,
 * HTTP 핸드셰이크 단계(SecurityConfig) 가 아닌 STOMP 프로토콜 레이어에서 JWT 를 검증한다.
 * SecurityConfig 에 {@code /ws/chat/**} permitAll 이 추가되어 있어야 한다.</p>
 *
 * @since 2026-05-19
 */
@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    private final StompAuthChannelInterceptor stompAuthChannelInterceptor;

    /**
     * {@link StompAuthChannelInterceptor} 를 주입한다.
     *
     * @param stompAuthChannelInterceptor CONNECT 프레임 JWT 검증 인터셉터
     */
    public WebSocketConfig(final StompAuthChannelInterceptor stompAuthChannelInterceptor) {
        this.stompAuthChannelInterceptor = stompAuthChannelInterceptor;
    }

    /**
     * {@code /ws/chat} STOMP 엔드포인트를 등록한다.
     *
     * <p>SockJS 폴백을 활성화하여 WebSocket 미지원 환경에서도 연결할 수 있다.
     * 운영 환경에서는 corsProperties 를 주입 받아 origin 화이트리스트 적용이 필요하다.</p>
     *
     * @param registry STOMP 엔드포인트 레지스트리
     */
    @Override
    public void registerStompEndpoints(final StompEndpointRegistry registry) {
        registry.addEndpoint("/ws/chat")
                .setAllowedOriginPatterns("*")
                .withSockJS();
    }

    /**
     * Simple 인메모리 브로커를 구성한다.
     *
     * <p>{@code /topic} 브로커: 구독 기반 broadcast (1:N).
     * {@code /queue} 브로커: 사용자 단위 개인 메시지 (1:1).
     * {@code /app} 애플리케이션 목적지 접두사: 컨트롤러의 {@code @MessageMapping} 으로 라우팅된다.</p>
     *
     * @param registry 메시지 브로커 레지스트리
     */
    @Override
    public void configureMessageBroker(final MessageBrokerRegistry registry) {
        registry.enableSimpleBroker("/topic", "/queue");
        registry.setApplicationDestinationPrefixes("/app");
        registry.setUserDestinationPrefix("/user");
    }

    /**
     * 인바운드 채널에 {@link StompAuthChannelInterceptor} 를 등록한다.
     *
     * <p>CONNECT 프레임이 수신될 때 인터셉터가 Authorization 헤더를 추출하여
     * JWT 검증 후 Principal 을 설정한다. 이후 모든 STOMP 프레임은 설정된 Principal 로 처리된다.</p>
     *
     * @param registration 채널 등록 빌더
     */
    @Override
    public void configureClientInboundChannel(final ChannelRegistration registration) {
        registration.interceptors(this.stompAuthChannelInterceptor);
    }
}
