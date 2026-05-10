package kr.echoturtle.gateway.filter;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.core.Ordered;
import org.springframework.http.ResponseCookie;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * {@link GuestSessionIssueGlobalFilter} 단위 테스트.
 *
 * <p>v10 contract: X-Guest-Created(intent flag) + X-Guest-Id(uuid) 2헤더가 모두 있을 때만 쿠키 발급.</p>
 */
@DisplayName("GuestSessionIssueGlobalFilter")
class GuestSessionIssueGlobalFilterTest {

    private GuestSessionIssueGlobalFilter filter;
    private GatewayFilterChain chain;

    @BeforeEach
    void setUp() {
        this.filter = new GuestSessionIssueGlobalFilter();
        this.chain = mock(GatewayFilterChain.class);
        when(this.chain.filter(any())).thenReturn(Mono.empty());
    }

    @Nested
    @DisplayName("Happy: 게스트 쿠키 발급")
    class HappyPath {

        @Test
        @DisplayName("X-Guest-Created: true + X-Guest-Id(유효 UUID) 두 헤더가 있으면 GUEST_SESSION 쿠키를 발급한다")
        void shouldIssueCookieWhenBothHeadersPresent() {
            // Given
            final String guestId = UUID.randomUUID().toString();
            final MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/raids").build();
            final MockServerWebExchange exchange = MockServerWebExchange.from(request);

            when(chain.filter(any())).thenAnswer(inv -> {
                exchange.getResponse().getHeaders().set("X-Guest-Created", "true");
                exchange.getResponse().getHeaders().set("X-Guest-Id", guestId);
                return Mono.empty();
            });

            // When
            StepVerifier.create(filter.filter(exchange, chain))
                    .verifyComplete();

            // Then: GUEST_SESSION 쿠키 발급
            final ResponseCookie cookie = exchange.getResponse().getCookies().getFirst("GUEST_SESSION");
            assertThat(cookie).isNotNull();
            assertThat(cookie.getValue()).isEqualTo(guestId);
            assertThat(cookie.isHttpOnly()).isTrue();
            assertThat(cookie.getSameSite()).isEqualTo("Lax");
            assertThat(cookie.getPath()).isEqualTo("/");
        }

        @Test
        @DisplayName("쿠키 발급 후 X-Guest-Created, X-Guest-Id 내부 signal 헤더가 응답에서 제거된다")
        void shouldRemoveBothSignalHeadersAfterIssuingCookie() {
            // Given
            final String guestId = UUID.randomUUID().toString();
            final MockServerWebExchange exchange = MockServerWebExchange.from(
                    MockServerHttpRequest.get("/api/v1/raids").build());

            when(chain.filter(any())).thenAnswer(inv -> {
                exchange.getResponse().getHeaders().set("X-Guest-Created", "true");
                exchange.getResponse().getHeaders().set("X-Guest-Id", guestId);
                return Mono.empty();
            });

            // When
            StepVerifier.create(filter.filter(exchange, chain))
                    .verifyComplete();

            // Then: 두 내부 signal 헤더 제거
            assertThat(exchange.getResponse().getHeaders().containsKey("X-Guest-Created")).isFalse();
            assertThat(exchange.getResponse().getHeaders().containsKey("X-Guest-Id")).isFalse();
        }

        @Test
        @DisplayName("X-Guest-Created 값이 대소문자 무관하게 TRUE여도 쿠키를 발급한다")
        void shouldIssueCookieWhenCreatedHeaderIsTrueIgnoreCase() {
            // Given
            final String guestId = UUID.randomUUID().toString();
            final MockServerWebExchange exchange = MockServerWebExchange.from(
                    MockServerHttpRequest.get("/api/v1/raids").build());

            when(chain.filter(any())).thenAnswer(inv -> {
                exchange.getResponse().getHeaders().set("X-Guest-Created", "TRUE");
                exchange.getResponse().getHeaders().set("X-Guest-Id", guestId);
                return Mono.empty();
            });

            // When
            StepVerifier.create(filter.filter(exchange, chain))
                    .verifyComplete();

            // Then
            assertThat(exchange.getResponse().getCookies().getFirst("GUEST_SESSION")).isNotNull();
        }

        @Test
        @DisplayName("필터 실행 순서가 LOWEST_PRECEDENCE - 20이다")
        void shouldHaveCorrectOrder() {
            assertThat(filter.getOrder()).isEqualTo(Ordered.LOWEST_PRECEDENCE - 20);
        }
    }

    @Nested
    @DisplayName("Edge: 헤더 누락 경계 조건")
    class EdgeCase {

        @Test
        @DisplayName("X-Guest-Created: true만 있고 X-Guest-Id가 없으면 쿠키를 발급하지 않는다")
        void shouldNotIssueCookieWhenGuestIdHeaderAbsent() {
            // Given: X-Guest-Id 없음
            final MockServerWebExchange exchange = MockServerWebExchange.from(
                    MockServerHttpRequest.get("/api/v1/raids").build());

            when(chain.filter(any())).thenAnswer(inv -> {
                exchange.getResponse().getHeaders().set("X-Guest-Created", "true");
                return Mono.empty();
            });

            // When
            StepVerifier.create(filter.filter(exchange, chain))
                    .verifyComplete();

            // Then: 쿠키 미발급
            assertThat(exchange.getResponse().getCookies().isEmpty()).isTrue();
        }

        @Test
        @DisplayName("X-Guest-Id만 있고 X-Guest-Created가 없으면 쿠키를 발급하지 않는다")
        void shouldNotIssueCookieWhenCreatedHeaderAbsent() {
            // Given: X-Guest-Created 없음
            final String guestId = UUID.randomUUID().toString();
            final MockServerWebExchange exchange = MockServerWebExchange.from(
                    MockServerHttpRequest.get("/api/v1/raids").build());

            when(chain.filter(any())).thenAnswer(inv -> {
                exchange.getResponse().getHeaders().set("X-Guest-Id", guestId);
                return Mono.empty();
            });

            // When
            StepVerifier.create(filter.filter(exchange, chain))
                    .verifyComplete();

            // Then: 쿠키 미발급
            assertThat(exchange.getResponse().getCookies().isEmpty()).isTrue();
        }

        @Test
        @DisplayName("두 헤더 모두 없으면 쿠키를 발급하지 않는다")
        void shouldNotIssueCookieWhenBothHeadersAbsent() {
            // Given: 헤더 없음
            final MockServerWebExchange exchange = MockServerWebExchange.from(
                    MockServerHttpRequest.get("/api/v1/raids").build());

            // When
            StepVerifier.create(filter.filter(exchange, chain))
                    .verifyComplete();

            // Then
            assertThat(exchange.getResponse().getCookies().isEmpty()).isTrue();
        }
    }

    @Nested
    @DisplayName("Negative: 잘못된 헤더 값")
    class NegativeCase {

        @Test
        @DisplayName("X-Guest-Created: false이면 쿠키를 발급하지 않는다")
        void shouldNotIssueCookieWhenCreatedIsFalse() {
            // Given
            final String guestId = UUID.randomUUID().toString();
            final MockServerWebExchange exchange = MockServerWebExchange.from(
                    MockServerHttpRequest.get("/api/v1/raids").build());

            when(chain.filter(any())).thenAnswer(inv -> {
                exchange.getResponse().getHeaders().set("X-Guest-Created", "false");
                exchange.getResponse().getHeaders().set("X-Guest-Id", guestId);
                return Mono.empty();
            });

            // When
            StepVerifier.create(filter.filter(exchange, chain))
                    .verifyComplete();

            // Then: false이므로 미발급
            assertThat(exchange.getResponse().getCookies().isEmpty()).isTrue();
        }

        @Test
        @DisplayName("X-Guest-Created: yes (true 외 값)이면 쿠키를 발급하지 않는다")
        void shouldNotIssueCookieWhenCreatedIsArbitraryString() {
            // Given
            final String guestId = UUID.randomUUID().toString();
            final MockServerWebExchange exchange = MockServerWebExchange.from(
                    MockServerHttpRequest.get("/api/v1/raids").build());

            when(chain.filter(any())).thenAnswer(inv -> {
                exchange.getResponse().getHeaders().set("X-Guest-Created", "yes");
                exchange.getResponse().getHeaders().set("X-Guest-Id", guestId);
                return Mono.empty();
            });

            // When
            StepVerifier.create(filter.filter(exchange, chain))
                    .verifyComplete();

            // Then
            assertThat(exchange.getResponse().getCookies().isEmpty()).isTrue();
        }

        @Test
        @DisplayName("X-Guest-Id가 UUID 형식이 아니면 쿠키를 발급하지 않는다")
        void shouldNotIssueCookieWhenGuestIdIsNotUuid() {
            // Given
            final MockServerWebExchange exchange = MockServerWebExchange.from(
                    MockServerHttpRequest.get("/api/v1/raids").build());

            when(chain.filter(any())).thenAnswer(inv -> {
                exchange.getResponse().getHeaders().set("X-Guest-Created", "true");
                exchange.getResponse().getHeaders().set("X-Guest-Id", "not-a-uuid");
                return Mono.empty();
            });

            // When
            StepVerifier.create(filter.filter(exchange, chain))
                    .verifyComplete();

            // Then: UUID 검증 실패 → 미발급
            assertThat(exchange.getResponse().getCookies().isEmpty()).isTrue();
        }

        @Test
        @DisplayName("X-Guest-Id가 비어있으면 쿠키를 발급하지 않는다")
        void shouldNotIssueCookieWhenGuestIdIsBlank() {
            // Given
            final MockServerWebExchange exchange = MockServerWebExchange.from(
                    MockServerHttpRequest.get("/api/v1/raids").build());

            when(chain.filter(any())).thenAnswer(inv -> {
                exchange.getResponse().getHeaders().set("X-Guest-Created", "true");
                exchange.getResponse().getHeaders().set("X-Guest-Id", "");
                return Mono.empty();
            });

            // When
            StepVerifier.create(filter.filter(exchange, chain))
                    .verifyComplete();

            // Then
            assertThat(exchange.getResponse().getCookies().isEmpty()).isTrue();
        }
    }
}
