package kr.echoturtle.chatmedia.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import kr.echoturtle.common.security.GuestAuthentication;
import kr.echoturtle.common.security.GuestPrincipal;
import kr.echoturtle.common.security.TrustedHeaders;
import kr.echoturtle.common.security.UserAuthentication;
import kr.echoturtle.common.security.UserPrincipal;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication.Type;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

/**
 * chat-media-service 보안 필터 체인 설정.
 *
 * <p>JWT 검증은 Gateway 가 수행하며, chat-media-service 는 신뢰 헤더를 읽어
 * SecurityContext 에 인증 객체를 주입한다.
 * {@code /internal/**} 는 서비스 간 호출 전용 — 인증 필수.
 * {@code /actuator/health/**} 는 k8s liveness/readiness probe 용 — permitAll.
 * 사진 binary 스트림 경로(raids/{raidId}/photos/{photoId}/binary)는
 * PUBLIC/RAID_ONLY 가시성 검증을
 * {@link kr.echoturtle.chatmedia.application.PhotoBinaryService} 가 담당하므로
 * Security 레이어는 permitAll 로 통과시킨다.</p>
 *
 * <p>{@code /ws/chat/**} 는 WebSocket HTTP 핸드셰이크 경로이므로 permitAll 로 열어두고,
 * 실제 인증은 STOMP CONNECT 프레임 레이어에서
 * {@link kr.echoturtle.chatmedia.infrastructure.websocket.StompAuthChannelInterceptor} 가 수행한다.</p>
 *
 * @since 2026-05-12
 */
@Configuration
@EnableMethodSecurity
@ConditionalOnWebApplication(type = Type.SERVLET)
public class SecurityConfig {

    /**
     * HTTP 보안 필터 체인을 구성한다.
     *
     * @param http HttpSecurity 빌더
     * @return 구성된 {@link SecurityFilterChain}
     * @throws Exception 설정 실패 시
     * @since 2026-05-12
     */
    @Bean
    public SecurityFilterChain filterChain(final HttpSecurity http) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .addFilterBefore(new TrustedHeaderAuthFilter(), UsernamePasswordAuthenticationFilter.class)
                .authorizeHttpRequests(reg -> reg
                        // Actuator 헬스 — k8s liveness/readiness probe
                        .requestMatchers("/actuator/health/**").permitAll()
                        .requestMatchers("/actuator/info").permitAll()
                        // Prometheus scrape
                        .requestMatchers("/actuator/prometheus").permitAll()
                        // WebSocket 핸드셰이크 — HTTP 레이어는 permitAll, STOMP CONNECT 레이어에서 JWT 검증
                        .requestMatchers("/ws/chat/**").permitAll()
                        // internal/** — 서비스 간 HMAC 인증 (후속 task 에서 InternalHmacAuthenticationFilter 추가)
                        .requestMatchers("/internal/**").authenticated()
                        // 사진 갤러리 목록은 PUBLIC 사진 조회를 위해 인증 없이 허용한다.
                        .requestMatchers(HttpMethod.GET, "/api/v1/chat/raids/*/photos").permitAll()
                        // 사진 binary 스트림: PUBLIC 사진은 비인증 허용. RAID_ONLY 권한 검증은 서비스 레이어 책임.
                        .requestMatchers(HttpMethod.GET, "/api/v1/chat/raids/*/photos/*/binary").permitAll()
                        // 채팅 메시지 목록은 비로그인 사용자도 read 허용 (사진 목록 정책과 동일).
                        // 전송(POST) 은 ChatMessageController 의 UserPrincipal 캐스트로 인증을 강제한다.
                        .requestMatchers(HttpMethod.GET, "/api/v1/chat/raids/*/messages").permitAll()
                        // 그 외 모든 endpoint 는 인증 필요
                        .anyRequest().authenticated()
                );
        return http.build();
    }

    /**
     * Gateway 발급 trusted header 를 읽어 SecurityContext 에 인증 객체를 주입한다.
     */
    static class TrustedHeaderAuthFilter extends OncePerRequestFilter {

        @Override
        protected void doFilterInternal(
                final HttpServletRequest request,
                final HttpServletResponse response,
                final FilterChain filterChain
        ) throws ServletException, IOException {
            final String userIdHeader = request.getHeader(TrustedHeaders.X_USER_ID);
            final String guestIdHeader = request.getHeader(TrustedHeaders.X_GUEST_ID);

            if (userIdHeader != null && !userIdHeader.isBlank()) {
                final String role = request.getHeader(TrustedHeaders.X_USER_ROLE);
                final String accountState = request.getHeader(TrustedHeaders.X_ACCOUNT_STATE);
                try {
                    final UUID userId = UUID.fromString(userIdHeader);
                    final UserPrincipal principal = new UserPrincipal(userId, role, accountState, null);
                    SecurityContextHolder.getContext().setAuthentication(new UserAuthentication(principal));
                } catch (final IllegalArgumentException ignored) {
                    // 잘못된 UUID 형식이면 인증 없이 통과하고 authorization 단계에서 거부된다.
                }
            } else if (guestIdHeader != null && !guestIdHeader.isBlank()) {
                try {
                    final UUID guestId = UUID.fromString(guestIdHeader);
                    final GuestPrincipal principal = new GuestPrincipal(guestId, guestId);
                    SecurityContextHolder.getContext().setAuthentication(new GuestAuthentication(principal));
                } catch (final IllegalArgumentException ignored) {
                    // 잘못된 UUID 형식이면 인증 없이 통과하고 authorization 단계에서 거부된다.
                }
            }

            filterChain.doFilter(request, response);
        }
    }
}
