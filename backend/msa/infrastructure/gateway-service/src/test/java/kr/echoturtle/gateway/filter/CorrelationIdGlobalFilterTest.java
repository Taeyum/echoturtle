package kr.echoturtle.gateway.filter;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.core.Ordered;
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
 * {@link CorrelationIdGlobalFilter} 단위 테스트.
 */
@DisplayName("CorrelationIdGlobalFilter")
class CorrelationIdGlobalFilterTest {

    private CorrelationIdGlobalFilter filter;
    private GatewayFilterChain chain;

    @BeforeEach
    void setUp() {
        this.filter = new CorrelationIdGlobalFilter();
        this.chain = mock(GatewayFilterChain.class);
        when(this.chain.filter(any())).thenReturn(Mono.empty());
    }

    @Nested
    @DisplayName("Happy: 상관 ID 전파")
    class HappyPath {

        @Test
        @DisplayName("X-Correlation-Id가 없으면 UUID를 생성하여 다운스트림 요청에 주입한다")
        void shouldGenerateCorrelationIdWhenAbsent() {
            // Given
            final MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/test").build();
            final MockServerWebExchange exchange = MockServerWebExchange.from(request);

            final ServerWebExchange[] captured = new ServerWebExchange[1];
            when(chain.filter(any())).thenAnswer(inv -> {
                captured[0] = inv.getArgument(0);
                return Mono.empty();
            });

            // When
            StepVerifier.create(filter.filter(exchange, chain))
                    .verifyComplete();

            // Then: 생성된 UUID 형식 X-Correlation-Id가 주입된다
            final String correlationId = captured[0].getRequest().getHeaders().getFirst("X-Correlation-Id");
            assertThat(correlationId).isNotNull().isNotBlank();
            // UUID 형식 검증
            assertThat(correlationId).matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
        }

        @Test
        @DisplayName("X-Correlation-Id가 이미 있으면 기존 값을 그대로 전파한다")
        void shouldPropagateExistingCorrelationId() {
            // Given
            final String existingId = "existing-correlation-id-123";
            final MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/test")
                    .header("X-Correlation-Id", existingId)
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

            // Then: 기존 ID가 그대로 전파된다
            assertThat(captured[0].getRequest().getHeaders().getFirst("X-Correlation-Id"))
                    .isEqualTo(existingId);
        }

        @Test
        @DisplayName("X-Correlation-Id가 응답 헤더에도 노출된다")
        void shouldExposeCorrelationIdInResponse() {
            // Given
            final MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/test").build();
            final MockServerWebExchange exchange = MockServerWebExchange.from(request);

            // When
            StepVerifier.create(filter.filter(exchange, chain))
                    .verifyComplete();

            // Then: 응답 헤더에도 X-Correlation-Id가 포함된다
            assertThat(exchange.getResponse().getHeaders().getFirst("X-Correlation-Id")).isNotNull();
        }

        @Test
        @DisplayName("요청과 응답의 X-Correlation-Id가 동일하다")
        void shouldHaveSameCorrelationIdInRequestAndResponse() {
            // Given
            final String existingId = "trace-id-456";
            final MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/test")
                    .header("X-Correlation-Id", existingId)
                    .build();
            final MockServerWebExchange exchange = MockServerWebExchange.from(request);

            // When
            StepVerifier.create(filter.filter(exchange, chain))
                    .verifyComplete();

            // Then: 응답의 X-Correlation-Id가 요청과 동일하다
            assertThat(exchange.getResponse().getHeaders().getFirst("X-Correlation-Id"))
                    .isEqualTo(existingId);
        }
    }

    @Nested
    @DisplayName("Edge: 경계 조건")
    class EdgeCase {

        @Test
        @DisplayName("필터 실행 순서가 HIGHEST_PRECEDENCE - 1이다")
        void shouldHaveHighestPrecedenceMinusOne() {
            assertThat(filter.getOrder()).isEqualTo(Ordered.HIGHEST_PRECEDENCE - 1);
        }
    }

    @Nested
    @DisplayName("Negative: 빈 값 처리")
    class NegativeCase {

        @Test
        @DisplayName("X-Correlation-Id가 빈 문자열이면 새 UUID를 생성한다")
        void shouldGenerateNewIdWhenCorrelationIdIsEmpty() {
            // Given
            final MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/test")
                    .header("X-Correlation-Id", "")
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

            // Then: 새 UUID가 생성된다
            final String correlationId = captured[0].getRequest().getHeaders().getFirst("X-Correlation-Id");
            assertThat(correlationId).isNotBlank();
        }
    }
}
