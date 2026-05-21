package kr.echoturtle.gateway.filter;

import com.fasterxml.jackson.databind.ObjectMapper;
import kr.echoturtle.gateway.client.GuestUserDto;
import kr.echoturtle.gateway.client.UserServiceClient;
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
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link GuestContextResolverGlobalFilter} 단위 테스트.
 *
 * <p>UserServiceClient는 mock으로 제어하여 200/404/5xx 시나리오를 검증한다.</p>
 */
@DisplayName("GuestContextResolverGlobalFilter")
class GuestContextResolverGlobalFilterTest {

    private static final String GUEST_ID = UUID.randomUUID().toString();
    private static final String USER_ID = UUID.randomUUID().toString();

    private UserServiceClient userServiceClient;
    private GuestContextResolverGlobalFilter filter;
    private GatewayFilterChain chain;

    @BeforeEach
    void setUp() {
        this.userServiceClient = mock(UserServiceClient.class);
        this.filter = new GuestContextResolverGlobalFilter(this.userServiceClient, new ObjectMapper());
        this.chain = mock(GatewayFilterChain.class);
        when(this.chain.filter(any())).thenReturn(Mono.empty());
    }

    @Nested
    @DisplayName("Happy: 게스트 컨텍스트 헤더 주입")
    class HappyPath {

        @Test
        @DisplayName("GUEST_SESSION 있음 + UserService 200 응답 → 헤더 4종 주입")
        void shouldInjectFourHeadersWhenUserServiceReturns200() {
            // Given
            when(userServiceClient.findByGuestId(GUEST_ID))
                    .thenReturn(Mono.just(new GuestUserDto(USER_ID)));

            final MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/raids")
                    .cookie(new HttpCookie("GUEST_SESSION", GUEST_ID))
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

            // Then: 헤더 4종 주입
            assertThat(captured[0].getRequest().getHeaders().getFirst("X-User-Id")).isEqualTo(USER_ID);
            assertThat(captured[0].getRequest().getHeaders().getFirst("X-User-Role")).isEqualTo("USER");
            assertThat(captured[0].getRequest().getHeaders().getFirst("X-Account-State")).isEqualTo("GUEST");
            assertThat(captured[0].getRequest().getHeaders().getFirst("X-Guest-Id")).isEqualTo(GUEST_ID);
        }
    }

    @Nested
    @DisplayName("Edge: 경계 조건")
    class EdgeCase {

        @Test
        @DisplayName("GUEST_SESSION 있음 + UserService 404 → 헤더 주입 없이 통과")
        void shouldPassThroughWhenUserServiceReturns404() {
            // Given
            when(userServiceClient.findByGuestId(GUEST_ID)).thenReturn(Mono.empty());

            final MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/raids")
                    .cookie(new HttpCookie("GUEST_SESSION", GUEST_ID))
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

            // Then: 헤더 주입 없음
            assertThat(captured[0].getRequest().getHeaders().containsKey("X-User-Id")).isFalse();
            assertThat(captured[0].getRequest().getHeaders().containsKey("X-Account-State")).isFalse();
        }

        @Test
        @DisplayName("GUEST_SESSION 없음 → UserService 호출 없이 통과")
        void shouldPassThroughWithoutCallingUserServiceWhenNoCookie() {
            // Given
            final MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/raids")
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
            verify(userServiceClient, never()).findByGuestId(anyString());
            assertThat(captured[0].getRequest().getHeaders().containsKey("X-Guest-Id")).isFalse();
        }

        @Test
        @DisplayName("AUTH_SESSION 쿠키가 있으면 UserService 호출 없이 통과 (JWT 필터 위임)")
        void shouldSkipWhenAuthSessionPresent() {
            // Given
            final MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/test")
                    .cookie(new HttpCookie("AUTH_SESSION", "jwt-token"))
                    .cookie(new HttpCookie("GUEST_SESSION", GUEST_ID))
                    .build();
            final MockServerWebExchange exchange = MockServerWebExchange.from(request);

            // When
            StepVerifier.create(filter.filter(exchange, chain))
                    .verifyComplete();

            // Then
            verify(userServiceClient, never()).findByGuestId(anyString());
        }

        @Test
        @DisplayName("UUID 형식이 아닌 GUEST_SESSION은 UserService 호출 없이 통과")
        void shouldSkipWhenGuestIdIsNotUuid() {
            // Given
            final MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/test")
                    .cookie(new HttpCookie("GUEST_SESSION", "not-a-uuid"))
                    .build();
            final MockServerWebExchange exchange = MockServerWebExchange.from(request);

            // When
            StepVerifier.create(filter.filter(exchange, chain))
                    .verifyComplete();

            // Then
            verify(userServiceClient, never()).findByGuestId(anyString());
        }

        @Test
        @DisplayName("필터 실행 순서가 HIGHEST_PRECEDENCE + 100이다")
        void shouldHaveCorrectOrder() {
            assertThat(filter.getOrder()).isEqualTo(Ordered.HIGHEST_PRECEDENCE + 100);
        }
    }

    @Nested
    @DisplayName("Negative: UserService 장애")
    class NegativeCase {

        @Test
        @DisplayName("GUEST_SESSION 있음 + UserService 5xx → 503 ProblemDetail 반환")
        void shouldReturn503WhenUserService5xx() {
            // Given
            when(userServiceClient.findByGuestId(GUEST_ID))
                    .thenReturn(Mono.error(new RuntimeException("Connection refused")));

            final MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/raids")
                    .cookie(new HttpCookie("GUEST_SESSION", GUEST_ID))
                    .build();
            final MockServerWebExchange exchange = MockServerWebExchange.from(request);

            // When & Then
            StepVerifier.create(filter.filter(exchange, chain))
                    .verifyComplete();

            assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        }

        @Test
        @DisplayName("UserService 5xx 응답은 application/problem+json Content-Type이다")
        void shouldReturnProblemJsonContentTypeWhenUserService5xx() {
            // Given
            when(userServiceClient.findByGuestId(GUEST_ID))
                    .thenReturn(Mono.error(new RuntimeException("timeout")));

            final MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/raids")
                    .cookie(new HttpCookie("GUEST_SESSION", GUEST_ID))
                    .build();
            final MockServerWebExchange exchange = MockServerWebExchange.from(request);

            // When & Then
            StepVerifier.create(filter.filter(exchange, chain))
                    .verifyComplete();

            assertThat(exchange.getResponse().getHeaders().getContentType())
                    .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
        }

        @Test
        @DisplayName("빈 문자열 GUEST_SESSION은 헤더 주입 없이 통과한다")
        void shouldPassThroughWhenGuestSessionIsEmpty() {
            // Given
            final MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/raids")
                    .cookie(new HttpCookie("GUEST_SESSION", ""))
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
            verify(userServiceClient, never()).findByGuestId(anyString());
            assertThat(captured[0].getRequest().getHeaders().containsKey("X-Guest-Id")).isFalse();
        }
    }
}
