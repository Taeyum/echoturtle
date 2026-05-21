package kr.echoturtle.engagement.config;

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
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.util.matcher.RegexRequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

/**
 * engagement-service 보안 필터 체인 설정.
 *
 * <p><b>신뢰 헤더 인증 모델</b>: Gateway 가 외부 요청에서 {@code X-User-*}, {@code X-Guest-*}
 * trusted header 를 stripping + JWT 검증 후 재주입한다. downstream 인 본 service 의
 * {@link TrustedHeaderAuthFilter} 는 그 헤더를 <b>검증 없이</b> 신뢰하여 SecurityContext 를 채운다.
 * HMAC / mTLS 검증은 없다.</p>
 *
 * <p><b>운영 환경 보안 전제 (필수)</b>:
 * <ul>
 *   <li>Gateway (8080) 만 외부 ingress 로 노출 — downstream 직접 포트 (engagement 는 8087) 는 외부 절대 차단.</li>
 *   <li>k8s NetworkPolicy / VPC SecurityGroup 로 ingress → gateway → downstream 만 허용.</li>
 *   <li>위 전제가 깨지면 외부에서 신뢰 헤더 spoofing 으로 권한 상승이 가능하다 — 운영 배포 정책으로 차단.</li>
 * </ul>
 * common-security 의 {@code TrustedHeaderStrippingFilter} 는 본 service 에서 활성화하지 않는다
 * ({@code echoturtle.security.trusted-header-stripping.enabled=false} 가 모든 profile 의 기본값).
 * 본 service 는 downstream 으로서 Gateway 가 재주입한 trusted header 를 그대로 신뢰해야 하며,
 * 자체적으로 stripping 을 활성화하면 HIGHEST_PRECEDENCE servlet filter 가 Spring Security
 * FilterChainProxy 보다 먼저 request 를 wrapping 하여 본 {@link TrustedHeaderAuthFilter} 의
 * {@code request.getHeader(...)} 가 모두 {@code null} 을 보게 되어 인증 객체 주입이 실패한다.
 * HMAC 서명 헤더 / mTLS 도입은 별 MR (이슈 #316 후속) 로 분리한다.</p>
 *
 * <p>공개 GET endpoint (raid-records/official, citizen, rankings, badges) 는
 * {@code permitAll} 로 인증을 강제하지 않는다.
 * JwtAuthFilter/GuestSessionFilter 가 SecurityContext 를 채우는 동작은 유지되며,
 * service layer 가 {@code instanceof UserPrincipal} 분기로 RAID_ONLY 가시성 필터를 수행한다.</p>
 *
 * <p>{@code /internal/test-fixture/scheduler/**} 는 local profile 한정으로 {@code permitAll} 처리한다.
 * E2E 시나리오에서 인증 헤더 없이 직접 호출하기 위함이다.
 * {@code @Profile("local")} + {@code @ConditionalOnProperty} 이중 보호로 운영에서 Bean 자체가 생성되지 않는다.</p>
 *
 * <p>그 외 {@code /internal/**} 는 반드시 인증이 필요하다.</p>
 *
 * <p><b>인증 실패 응답</b>: {@link org.springframework.security.web.authentication.HttpStatusEntryPoint}
 * 로 미인증 요청에 {@code 401 Unauthorized} 를 반환한다.
 * Spring Security 기본 동작(Form Login 리다이렉트 또는 403)을 Stateless MSA 정책에 맞게 교체한다.</p>
 *
 * @since 2026-05-11
 */
@Configuration
@EnableMethodSecurity
@ConditionalOnWebApplication(type = Type.SERVLET)
public class SecurityConfig {

    /**
     * UUID 형식 정규식 패턴.
     *
     * <p>monolithic-app 의 패턴과 동일하게 유지하여 parity 를 보장한다.</p>
     */
    private static final String UUID_PATTERN =
            "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}";

    /**
     * HTTP 보안 필터 체인을 구성한다.
     *
     * @param http HttpSecurity 빌더
     * @return 구성된 {@link SecurityFilterChain}
     * @throws Exception 설정 실패 시
     * @since 2026-05-11
     */
    @Bean
    public SecurityFilterChain filterChain(final HttpSecurity http) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(ex -> ex
                        // 미인증 요청에 401 반환 — 기본 동작(302 리다이렉트 또는 403)을 교체한다.
                        // Stateless MSA 환경에서 인증 실패는 401 Unauthorized 가 올바른 응답이다.
                        .authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED))
                )
                .addFilterBefore(new TrustedHeaderAuthFilter(), UsernamePasswordAuthenticationFilter.class)
                .authorizeHttpRequests(reg -> reg
                        // Actuator 헬스 — k8s liveness/readiness probe
                        .requestMatchers("/actuator/health/**").permitAll()
                        .requestMatchers("/actuator/info").permitAll()
                        // Prometheus scrape
                        .requestMatchers("/actuator/prometheus").permitAll()
                        // test-fixture scheduler — local 프로파일 한정, @Profile("local") + @ConditionalOnProperty 이중 보호
                        // E2E 시나리오에서 인증 헤더 없이 직접 호출하므로 permitAll 로 허용한다.
                        // 운영 환경에서는 Bean 자체가 생성되지 않으므로 이 matcher 는 무의미하다.
                        .requestMatchers("/internal/test-fixture/scheduler/**").permitAll()
                        // internal/raids/** — chat-media 등 cross-service permission 조회 (gateway 가 /internal/** 외부 차단)
                        .requestMatchers("/internal/raids/**").permitAll()
                        // internal/** — InternalHmacAuthenticationFilter 가 서비스 간 HMAC 검증 (다음 단계 추가)
                        .requestMatchers("/internal/**").authenticated()
                        // 레이드 단건 공개 조회 — UUID RegexRequestMatcher 로 PathVariable 형태 처리
                        .requestMatchers(new RegexRequestMatcher(
                                "^/api/v1/raids/" + UUID_PATTERN + "$",
                                HttpMethod.GET.name()
                        )).permitAll()
                        // SSE 스트림 — EventSource 는 Authorization 헤더 미지원, ticket 기반 인증
                        // query string (?ticket=...) 포함 URI 와 매칭되도록 끝에 (?:\\?.*)?$ 를 붙인다
                        .requestMatchers(new RegexRequestMatcher(
                                "^/api/v1/raids/" + UUID_PATTERN + "/trash-stream(?:\\?.*)?$",
                                HttpMethod.GET.name()
                        )).permitAll()
                        // 공개 read endpoint — auth_contract = public + optional auth context.
                        // SecurityContext 채움은 유지되며, service layer 가 가시성 필터를 분기한다.
                        .requestMatchers(HttpMethod.GET,
                                // 레이드 목록 — 공식/시민 공개 조회 (monolithic parity)
                                "/api/v1/raids/official",
                                "/api/v1/raids/citizen",
                                "/api/v1/raids/citizen/location-stats",
                                "/api/v1/raids/citizen/explore",
                                "/api/v1/raid-records/official",
                                "/api/v1/raid-records/official/{raidId}",
                                "/api/v1/raid-records/official/{raidId}/trash-photos",
                                "/api/v1/raid-records/citizen",
                                "/api/v1/raid-records/citizen/{raidId}",
                                "/api/v1/rankings/cumulative",
                                "/api/v1/turtle-stats/ranking",
                                "/api/v1/badges",
                                // robot-collection 집계 공개 조회
                                "/api/v1/raids/{raidId}/trash-summary",
                                // home-service / robot-collection-service composite 용 downstream read — 인증 불필요
                                "/api/v1/raids/active",
                                "/api/v1/raids/active-count",
                                "/api/v1/raids/{raidId}/participants-count",
                                // 공식 레이드 누적 참여자 수 — home-service composite 용 공개 read
                                "/api/v1/participations/cumulative/official-count",
                                // home 화면 active/idle 탭 — 비회원 공개
                                "/api/v1/raids/home/active",
                                "/api/v1/raids/home/idle",
                                // 참여 공유 카드 — SNS 공유용 공개 read (비회원 허용)
                                "/api/v1/participations/*/share-card",
                                // Kakao map static 이미지 proxy — SNS 공유용 공개 (비회원 허용)
                                "/api/v1/share/map-image",
                                // 레이드 실시간 쓰레기 통계/사진 — monolithic permitAll 정합
                                "/api/v1/raids/{raidId}/trash-stats/live",
                                "/api/v1/raids/{raidId}/trash-photos/live"
                        ).permitAll()
                        // 그 외 모든 endpoint 는 인증 필요
                        .anyRequest().authenticated()
                );
        return http.build();
    }

    /**
     * Gateway 발급 trusted header 를 읽어 SecurityContext 에 인증 객체를 주입한다.
     *
     * <p>X-User-Id 가 있으면 {@link UserAuthentication}, X-Guest-Id 가 있으면 {@link GuestAuthentication}
     * 을 주입한다. 헤더가 없으면 SecurityContext 를 채우지 않고 다음 필터로 통과시킨다 — 공개 endpoint
     * 의 anonymous 호출을 허용하기 위함이다.</p>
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
