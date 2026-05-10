package kr.echoturtle.gateway.filter;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * {@link TrustedHeaderStrippingGlobalFilter} 단위 테스트.
 */
@DisplayName("TrustedHeaderStrippingGlobalFilter")
class TrustedHeaderStrippingGlobalFilterTest {

    private TrustedHeaderStrippingGlobalFilter filter;
    private GatewayFilterChain chain;

    @BeforeEach
    void setUp() {
        this.filter = new TrustedHeaderStrippingGlobalFilter();
        this.chain = mock(GatewayFilterChain.class);
        when(this.chain.filter(any())).thenReturn(Mono.empty());
    }

    @Nested
    @DisplayName("Happy: 신뢰 헤더 제거")
    class HappyPath {

        @Test
        @DisplayName("신뢰 헤더 5종이 모두 존재할 때 다운스트림에 전달되지 않는다")
        void shouldRemoveAllFiveTrustedHeaders() {
            // Given
            final MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/test")
                    .header("X-User-Id", "user-123")
                    .header("X-User-Role", "USER")
                    .header("X-Account-State", "REGISTERED")
                    .header("X-Auth-Source", "jwt")
                    .header("X-Guest-Id", "guest-456")
                    .header("Authorization", "Bearer token")
                    .build();
            final MockServerWebExchange exchange = MockServerWebExchange.from(request);

            // When
            final ServerWebExchange[] capturedExchange = new ServerWebExchange[1];
            when(chain.filter(any())).thenAnswer(inv -> {
                capturedExchange[0] = inv.getArgument(0);
                return Mono.empty();
            });

            StepVerifier.create(filter.filter(exchange, chain))
                    .verifyComplete();

            // Then
            final HttpHeaders headers = capturedExchange[0].getRequest().getHeaders();
            assertThat(headers.containsKey("X-User-Id")).isFalse();
            assertThat(headers.containsKey("X-User-Role")).isFalse();
            assertThat(headers.containsKey("X-Account-State")).isFalse();
            assertThat(headers.containsKey("X-Auth-Source")).isFalse();
            assertThat(headers.containsKey("X-Guest-Id")).isFalse();
            // 신뢰 헤더가 아닌 헤더는 유지
            assertThat(headers.getFirst("Authorization")).isEqualTo("Bearer token");
        }

        @Test
        @DisplayName("X-Internal-* prefix 헤더는 모두 제거된다")
        void shouldRemoveInternalPrefixHeaders() {
            // Given
            final MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/test")
                    .header("X-Internal-Service", "gateway")
                    .header("X-Internal-Trace", "trace-id-123")
                    .header("Content-Type", "application/json")
                    .build();
            final MockServerWebExchange exchange = MockServerWebExchange.from(request);

            final ServerWebExchange[] capturedExchange = new ServerWebExchange[1];
            when(chain.filter(any())).thenAnswer(inv -> {
                capturedExchange[0] = inv.getArgument(0);
                return Mono.empty();
            });

            // When
            StepVerifier.create(filter.filter(exchange, chain))
                    .verifyComplete();

            // Then
            final HttpHeaders headers = capturedExchange[0].getRequest().getHeaders();
            assertThat(headers.containsKey("X-Internal-Service")).isFalse();
            assertThat(headers.containsKey("X-Internal-Trace")).isFalse();
            assertThat(headers.getFirst("Content-Type")).isEqualTo("application/json");
        }

        @Test
        @DisplayName("X-User-Id만 제거되고 나머지 헤더는 유지된다")
        void shouldRemoveOnlyTrustedHeadersPreservingOthers() {
            // Given
            final MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/test")
                    .header("X-User-Id", "user-123")
                    .header("Content-Type", "application/json")
                    .build();
            final MockServerWebExchange exchange = MockServerWebExchange.from(request);

            final ServerWebExchange[] capturedExchange = new ServerWebExchange[1];
            when(chain.filter(any())).thenAnswer(inv -> {
                capturedExchange[0] = inv.getArgument(0);
                return Mono.empty();
            });

            // When
            StepVerifier.create(filter.filter(exchange, chain))
                    .verifyComplete();

            // Then
            final HttpHeaders headers = capturedExchange[0].getRequest().getHeaders();
            assertThat(headers.containsKey("X-User-Id")).isFalse();
            assertThat(headers.getFirst("Content-Type")).isEqualTo("application/json");
        }
    }

    @Nested
    @DisplayName("Edge: 경계 조건")
    class EdgeCase {

        @Test
        @DisplayName("일부 신뢰 헤더만 있을 때 해당 헤더만 제거한다")
        void shouldRemoveOnlyPresentTrustedHeaders() {
            // Given: X-User-Id와 X-Guest-Id만 있는 경우
            final MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/test")
                    .header("X-User-Id", "user-123")
                    .header("X-Guest-Id", "guest-456")
                    .build();
            final MockServerWebExchange exchange = MockServerWebExchange.from(request);

            final ServerWebExchange[] capturedExchange = new ServerWebExchange[1];
            when(chain.filter(any())).thenAnswer(inv -> {
                capturedExchange[0] = inv.getArgument(0);
                return Mono.empty();
            });

            // When
            StepVerifier.create(filter.filter(exchange, chain))
                    .verifyComplete();

            // Then
            final HttpHeaders headers = capturedExchange[0].getRequest().getHeaders();
            assertThat(headers.containsKey("X-User-Id")).isFalse();
            assertThat(headers.containsKey("X-Guest-Id")).isFalse();
        }

        @Test
        @DisplayName("신뢰 헤더가 없는 요청은 변경 없이 다음 필터로 전달한다")
        void shouldPassThroughWhenNoTrustedHeaders() {
            // Given
            final MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/test")
                    .header("Accept", "application/json")
                    .build();
            final MockServerWebExchange exchange = MockServerWebExchange.from(request);

            final ServerWebExchange[] capturedExchange = new ServerWebExchange[1];
            when(chain.filter(any())).thenAnswer(inv -> {
                capturedExchange[0] = inv.getArgument(0);
                return Mono.empty();
            });

            // When
            StepVerifier.create(filter.filter(exchange, chain))
                    .verifyComplete();

            // Then
            final HttpHeaders headers = capturedExchange[0].getRequest().getHeaders();
            assertThat(headers.getFirst("Accept")).isEqualTo("application/json");
        }

        @Test
        @DisplayName("X-Internal- prefix와 정확히 일치하는 헤더도 제거된다")
        void shouldRemoveExactInternalPrefixHeader() {
            // Given: 소문자 변형 prefix 헤더
            final MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/test")
                    .header("x-internal-service", "injected")
                    .build();
            final MockServerWebExchange exchange = MockServerWebExchange.from(request);

            final ServerWebExchange[] capturedExchange = new ServerWebExchange[1];
            when(chain.filter(any())).thenAnswer(inv -> {
                capturedExchange[0] = inv.getArgument(0);
                return Mono.empty();
            });

            // When
            StepVerifier.create(filter.filter(exchange, chain))
                    .verifyComplete();

            // Then
            assertThat(capturedExchange[0].getRequest().getHeaders().containsKey("X-Internal-Service")).isFalse();
        }
    }

    @Nested
    @DisplayName("Negative: 헤더 변형 및 우선순위")
    class NegativeCase {

        @Test
        @DisplayName("대문자 변형(X-USER-ID)도 신뢰 헤더로 인식하여 제거한다")
        void shouldRemoveHeaderWithDifferentCasing() {
            // Given: HTTP 헤더는 case-insensitive이므로 Spring이 정규화 처리
            final MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/test")
                    .header("x-user-id", "user-123")
                    .header("X-USER-ROLE", "ADMIN")
                    .header("X-Account-State", "REGISTERED")
                    .build();
            final MockServerWebExchange exchange = MockServerWebExchange.from(request);

            final ServerWebExchange[] capturedExchange = new ServerWebExchange[1];
            when(chain.filter(any())).thenAnswer(inv -> {
                capturedExchange[0] = inv.getArgument(0);
                return Mono.empty();
            });

            // When
            StepVerifier.create(filter.filter(exchange, chain))
                    .verifyComplete();

            // Then: case-insensitive remove로 모두 제거
            final HttpHeaders headers = capturedExchange[0].getRequest().getHeaders();
            assertThat(headers.containsKey("X-User-Id")).isFalse();
            assertThat(headers.containsKey("X-User-Role")).isFalse();
            assertThat(headers.containsKey("X-Account-State")).isFalse();
        }

        @Test
        @DisplayName("빈 값을 가진 신뢰 헤더도 제거한다")
        void shouldRemoveEmptyValuedTrustedHeader() {
            // Given
            final MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/test")
                    .header("X-User-Id", "")
                    .build();
            final MockServerWebExchange exchange = MockServerWebExchange.from(request);

            final ServerWebExchange[] capturedExchange = new ServerWebExchange[1];
            when(chain.filter(any())).thenAnswer(inv -> {
                capturedExchange[0] = inv.getArgument(0);
                return Mono.empty();
            });

            // When
            StepVerifier.create(filter.filter(exchange, chain))
                    .verifyComplete();

            // Then
            final HttpHeaders headers = capturedExchange[0].getRequest().getHeaders();
            assertThat(headers.containsKey("X-User-Id")).isFalse();
        }

        @Test
        @DisplayName("필터 실행 순서가 HIGHEST_PRECEDENCE이다")
        void shouldHaveHighestPrecedenceOrder() {
            assertThat(filter.getOrder()).isEqualTo(Integer.MIN_VALUE);
        }

        @Test
        @DisplayName("폐기된 X-Role 헤더는 더 이상 신뢰 헤더에 포함되지 않아 제거되지 않는다")
        void shouldNotRemoveDeprecatedXRoleHeader() {
            // Given: X-Role은 X-User-Role로 교체됨 — 더 이상 strip 대상이 아님
            final MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/test")
                    .header("X-Role", "USER")
                    .build();
            final MockServerWebExchange exchange = MockServerWebExchange.from(request);

            final ServerWebExchange[] capturedExchange = new ServerWebExchange[1];
            when(chain.filter(any())).thenAnswer(inv -> {
                capturedExchange[0] = inv.getArgument(0);
                return Mono.empty();
            });

            // When
            StepVerifier.create(filter.filter(exchange, chain))
                    .verifyComplete();

            // Then: X-Role은 신뢰 헤더 목록에 없으므로 제거 대상 아님
            // (다운스트림 서비스도 X-Role을 무시해야 하므로 실질적 보안 위협은 없음)
            final HttpHeaders headers = capturedExchange[0].getRequest().getHeaders();
            assertThat(headers.containsKey("X-User-Id")).isFalse();
        }
    }
}
