package kr.echoturtle.gateway.filter;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.core.Ordered;
import org.springframework.http.HttpCookie;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.util.Date;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * {@link JwtAuthGlobalFilter} 단위 테스트.
 *
 * <p>RS256 토큰 생성은 Nimbus JOSE+JWT 라이브러리를 사용하며,
 * {@link ReactiveJwtDecoder}는 mock으로 제어한다.</p>
 */
@DisplayName("JwtAuthGlobalFilter")
class JwtAuthGlobalFilterTest {

    private static RSAKey rsaKey;
    private static RSASSASigner signer;

    private ReactiveJwtDecoder jwtDecoder;
    private JwtAuthGlobalFilter filter;
    private GatewayFilterChain chain;

    @BeforeAll
    static void generateRsaKey() throws JOSEException {
        rsaKey = new RSAKeyGenerator(2048).keyID("test-key").generate();
        signer = new RSASSASigner(rsaKey);
    }

    @BeforeEach
    void setUp() {
        this.jwtDecoder = mock(ReactiveJwtDecoder.class);
        this.filter = new JwtAuthGlobalFilter(this.jwtDecoder, new ObjectMapper());
        this.chain = mock(GatewayFilterChain.class);
        when(this.chain.filter(any())).thenReturn(Mono.empty());
    }

    /**
     * Spring Security Jwt 객체를 mock으로 구성하여 decoder가 반환하도록 설정한다.
     */
    private void mockDecoderReturn(final String subject, final String role, final String accountState) {
        final org.springframework.security.oauth2.jwt.Jwt jwt =
                org.springframework.security.oauth2.jwt.Jwt.withTokenValue("test-token")
                        .header("alg", "RS256")
                        .subject(subject)
                        .issuedAt(java.time.Instant.now())
                        .expiresAt(java.time.Instant.now().plusSeconds(3600))
                        .claim("role", role)
                        .claim("accountState", accountState)
                        .build();
        when(this.jwtDecoder.decode(anyString())).thenReturn(Mono.just(jwt));
    }

    @Nested
    @DisplayName("Happy: 유효 토큰 처리")
    class HappyPath {

        @Test
        @DisplayName("유효한 JWT가 있으면 X-User-Id, X-User-Role, X-Account-State 헤더를 다운스트림에 주입한다")
        void shouldInjectUserIdAndRoleAndAccountStateWhenValidToken() {
            // Given
            mockDecoderReturn("user-123", "USER", "REGISTERED");
            final MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/test")
                    .cookie(new HttpCookie("AUTH_SESSION", "test-token"))
                    .build();
            final MockServerWebExchange exchange = MockServerWebExchange.from(request);

            final ServerWebExchange[] captured = new ServerWebExchange[1];
            when(chain.filter(any())).thenAnswer(inv -> {
                captured[0] = inv.getArgument(0);
                return Mono.empty();
            });

            // When
            StepVerifier.create(filter.filter(exchange, chain))
                    .verifyComplete();

            // Then
            assertThat(captured[0].getRequest().getHeaders().getFirst("X-User-Id")).isEqualTo("user-123");
            assertThat(captured[0].getRequest().getHeaders().getFirst("X-User-Role")).isEqualTo("USER");
            assertThat(captured[0].getRequest().getHeaders().getFirst("X-Account-State")).isEqualTo("REGISTERED");
            assertThat(captured[0].getRequest().getHeaders().getFirst("X-Auth-Source")).isEqualTo("jwt");
        }

        @Test
        @DisplayName("ADMIN 역할 토큰도 정상적으로 역할 헤더가 주입된다")
        void shouldInjectAdminRole() {
            // Given
            mockDecoderReturn("admin-001", "ADMIN", "REGISTERED");
            final MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/admin/users")
                    .cookie(new HttpCookie("AUTH_SESSION", "test-token"))
                    .build();
            final MockServerWebExchange exchange = MockServerWebExchange.from(request);

            final ServerWebExchange[] captured = new ServerWebExchange[1];
            when(chain.filter(any())).thenAnswer(inv -> {
                captured[0] = inv.getArgument(0);
                return Mono.empty();
            });

            // When
            StepVerifier.create(filter.filter(exchange, chain))
                    .verifyComplete();

            // Then
            assertThat(captured[0].getRequest().getHeaders().getFirst("X-User-Role")).isEqualTo("ADMIN");
        }

        @Test
        @DisplayName("role claim이 없을 때 기본값 USER가 주입된다")
        void shouldInjectDefaultRoleWhenClaimAbsent() {
            // Given: role claim 없이 subject만 있는 JWT
            final org.springframework.security.oauth2.jwt.Jwt jwt =
                    org.springframework.security.oauth2.jwt.Jwt.withTokenValue("test-token")
                            .header("alg", "RS256")
                            .subject("user-456")
                            .issuedAt(java.time.Instant.now())
                            .expiresAt(java.time.Instant.now().plusSeconds(3600))
                            .build();
            when(jwtDecoder.decode(anyString())).thenReturn(Mono.just(jwt));

            final MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/test")
                    .cookie(new HttpCookie("AUTH_SESSION", "test-token"))
                    .build();
            final MockServerWebExchange exchange = MockServerWebExchange.from(request);

            final ServerWebExchange[] captured = new ServerWebExchange[1];
            when(chain.filter(any())).thenAnswer(inv -> {
                captured[0] = inv.getArgument(0);
                return Mono.empty();
            });

            // When
            StepVerifier.create(filter.filter(exchange, chain))
                    .verifyComplete();

            // Then
            assertThat(captured[0].getRequest().getHeaders().getFirst("X-User-Role")).isEqualTo("USER");
            assertThat(captured[0].getRequest().getHeaders().getFirst("X-Account-State")).isEqualTo("REGISTERED");
        }
    }

    @Nested
    @DisplayName("Edge: 토큰 없음 통과")
    class EdgeCase {

        @Test
        @DisplayName("AUTH_SESSION 쿠키가 없으면 인증 없이 다음 필터로 통과한다")
        void shouldPassThroughWhenNoToken() {
            // Given
            final MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/test")
                    .build();
            final MockServerWebExchange exchange = MockServerWebExchange.from(request);

            final ServerWebExchange[] captured = new ServerWebExchange[1];
            when(chain.filter(any())).thenAnswer(inv -> {
                captured[0] = inv.getArgument(0);
                return Mono.empty();
            });

            // When
            StepVerifier.create(filter.filter(exchange, chain))
                    .verifyComplete();

            // Then: X-User-Id 헤더가 주입되지 않아야 한다
            assertThat(captured[0].getRequest().getHeaders().containsKey("X-User-Id")).isFalse();
        }

        @Test
        @DisplayName("AUTH_SESSION 쿠키가 없으면 X-User-Role 헤더도 주입되지 않는다")
        void shouldNotInjectRoleWhenNoToken() {
            // Given: GUEST_SESSION만 있는 경우
            final MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/test")
                    .cookie(new HttpCookie("GUEST_SESSION", UUID.randomUUID().toString()))
                    .build();
            final MockServerWebExchange exchange = MockServerWebExchange.from(request);

            final ServerWebExchange[] captured = new ServerWebExchange[1];
            when(chain.filter(any())).thenAnswer(inv -> {
                captured[0] = inv.getArgument(0);
                return Mono.empty();
            });

            // When
            StepVerifier.create(filter.filter(exchange, chain))
                    .verifyComplete();

            // Then
            assertThat(captured[0].getRequest().getHeaders().containsKey("X-User-Role")).isFalse();
        }

        @Test
        @DisplayName("필터 실행 순서가 HIGHEST_PRECEDENCE + 200이다")
        void shouldHaveCorrectOrder() {
            assertThat(filter.getOrder()).isEqualTo(Ordered.HIGHEST_PRECEDENCE + 200);
        }
    }

    @Nested
    @DisplayName("Negative: 유효하지 않은 토큰")
    class NegativeCase {

        @Test
        @DisplayName("만료된 토큰이면 anonymous 로 다운스트림에 통과한다 (monolithic parity)")
        void shouldPassThroughAnonymouslyWhenExpiredToken() {
            // Given
            when(jwtDecoder.decode(anyString()))
                    .thenReturn(Mono.error(new JwtException("토큰이 만료되었습니다")));
            final MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/test")
                    .cookie(new HttpCookie("AUTH_SESSION", "expired-token"))
                    .build();
            final MockServerWebExchange exchange = MockServerWebExchange.from(request);

            final ServerWebExchange[] captured = new ServerWebExchange[1];
            when(chain.filter(any())).thenAnswer(inv -> {
                captured[0] = inv.getArgument(0);
                return Mono.empty();
            });

            // When & Then
            StepVerifier.create(filter.filter(exchange, chain))
                    .verifyComplete();

            assertThat(exchange.getResponse().getStatusCode()).isNull();
            assertThat(captured[0].getRequest().getHeaders().containsKey("X-User-Id")).isFalse();
            assertThat(captured[0].getRequest().getHeaders().containsKey("X-Auth-Source")).isFalse();
        }

        @Test
        @DisplayName("위조된 서명의 토큰이면 anonymous 로 다운스트림에 통과한다 (monolithic parity)")
        void shouldPassThroughAnonymouslyWhenTamperedToken() {
            // Given
            when(jwtDecoder.decode(anyString()))
                    .thenReturn(Mono.error(new JwtException("서명 검증 실패")));
            final MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/admin/users")
                    .cookie(new HttpCookie("AUTH_SESSION", "tampered-token"))
                    .build();
            final MockServerWebExchange exchange = MockServerWebExchange.from(request);

            final ServerWebExchange[] captured = new ServerWebExchange[1];
            when(chain.filter(any())).thenAnswer(inv -> {
                captured[0] = inv.getArgument(0);
                return Mono.empty();
            });

            // When & Then
            StepVerifier.create(filter.filter(exchange, chain))
                    .verifyComplete();

            assertThat(exchange.getResponse().getStatusCode()).isNull();
            assertThat(captured[0].getRequest().getHeaders().containsKey("X-User-Id")).isFalse();
        }

        @Test
        @DisplayName("subject가 비어있는 JWT는 401 Unauthorized 응답을 반환한다")
        void shouldReturn401WhenSubjectIsBlank() {
            // Given: subject가 없는 JWT
            final org.springframework.security.oauth2.jwt.Jwt jwt =
                    org.springframework.security.oauth2.jwt.Jwt.withTokenValue("no-subject-token")
                            .header("alg", "RS256")
                            .issuedAt(java.time.Instant.now())
                            .expiresAt(java.time.Instant.now().plusSeconds(3600))
                            .build();
            when(jwtDecoder.decode(anyString())).thenReturn(Mono.just(jwt));

            final MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/test")
                    .cookie(new HttpCookie("AUTH_SESSION", "no-subject-token"))
                    .build();
            final MockServerWebExchange exchange = MockServerWebExchange.from(request);

            // When & Then
            StepVerifier.create(filter.filter(exchange, chain))
                    .verifyComplete();

            assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        }

        @Test
        @DisplayName("subject 누락 401 응답은 application/problem+json Content-Type 이다 (위조 의심)")
        void shouldReturnProblemJsonContentTypeWhenSubjectBlank() {
            // Given: subject 누락 JWT
            final org.springframework.security.oauth2.jwt.Jwt jwt =
                    org.springframework.security.oauth2.jwt.Jwt.withTokenValue("no-subject-token")
                            .header("alg", "RS256")
                            .issuedAt(java.time.Instant.now())
                            .expiresAt(java.time.Instant.now().plusSeconds(3600))
                            .build();
            when(jwtDecoder.decode(anyString())).thenReturn(Mono.just(jwt));

            final MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/test")
                    .cookie(new HttpCookie("AUTH_SESSION", "no-subject-token"))
                    .build();
            final MockServerWebExchange exchange = MockServerWebExchange.from(request);

            // When & Then
            StepVerifier.create(filter.filter(exchange, chain))
                    .verifyComplete();

            assertThat(exchange.getResponse().getHeaders().getContentType())
                    .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
        }
    }
}
