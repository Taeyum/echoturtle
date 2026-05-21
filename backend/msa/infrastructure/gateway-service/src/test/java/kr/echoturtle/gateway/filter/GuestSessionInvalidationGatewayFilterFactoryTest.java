package kr.echoturtle.gateway.filter;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.core.io.buffer.DefaultDataBufferFactory;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseCookie;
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
 * {@link GuestSessionInvalidationGatewayFilterFactory} 단위 테스트.
 *
 * <p>v7/v10 contract: Auth route 응답 body JSON의 {@code invalidateGuestSession: true} 감지 시
 * GUEST_SESSION 쿠키를 Max-Age=0으로 만료. body 자체는 변경하지 않는다.</p>
 */
@DisplayName("GuestSessionInvalidationGatewayFilterFactory")
class GuestSessionInvalidationGatewayFilterFactoryTest {

    private GuestSessionInvalidationGatewayFilterFactory factory;

    @BeforeEach
    void setUp() {
        this.factory = new GuestSessionInvalidationGatewayFilterFactory(new ObjectMapper());
    }

    // -----------------------------------------------------------------------
    // shouldInvalidate() 단위 테스트 (JSON 파싱 로직 직접 검증)
    // -----------------------------------------------------------------------

    @Nested
    @DisplayName("shouldInvalidate: JSON 파싱 단위 검증")
    class ShouldInvalidateUnit {

        @Test
        @DisplayName("invalidateGuestSession: true(boolean) → true 반환")
        void returnsTrueWhenFieldIsTrue() {
            final byte[] body = "{\"invalidateGuestSession\": true}".getBytes();
            assertThat(factory.shouldInvalidate(body)).isTrue();
        }

        @Test
        @DisplayName("invalidateGuestSession: false(boolean) → false 반환")
        void returnsFalseWhenFieldIsFalse() {
            final byte[] body = "{\"invalidateGuestSession\": false}".getBytes();
            assertThat(factory.shouldInvalidate(body)).isFalse();
        }

        @Test
        @DisplayName("invalidateGuestSession 필드 없음 → false 반환")
        void returnsFalseWhenFieldAbsent() {
            final byte[] body = "{\"data\": {\"userId\": 1}}".getBytes();
            assertThat(factory.shouldInvalidate(body)).isFalse();
        }

        @Test
        @DisplayName("빈 body → false 반환")
        void returnsFalseForEmptyBody() {
            assertThat(factory.shouldInvalidate(new byte[0])).isFalse();
        }

        @Test
        @DisplayName("malformed JSON → false 반환 (응답 파괴 금지)")
        void returnsFalseForMalformedJson() {
            final byte[] body = "{\"invalidate".getBytes();
            assertThat(factory.shouldInvalidate(body)).isFalse();
        }

        @Test
        @DisplayName("invalidateGuestSession: \"true\"(string) → asBoolean에 의해 true 반환")
        void returnsTrueWhenFieldIsStringTrue() {
            // Jackson JsonNode.asBoolean(false): string "true" → true
            final byte[] body = "{\"invalidateGuestSession\": \"true\"}".getBytes();
            assertThat(factory.shouldInvalidate(body)).isTrue();
        }

        @Test
        @DisplayName("invalidateGuestSession: null → false 반환")
        void returnsFalseWhenFieldIsNull() {
            final byte[] body = "{\"invalidateGuestSession\": null}".getBytes();
            assertThat(factory.shouldInvalidate(body)).isFalse();
        }
    }

    // -----------------------------------------------------------------------
    // filter 통합 동작 테스트 — writeWith 경로 직접 검증
    // -----------------------------------------------------------------------

    @Nested
    @DisplayName("Happy: 쿠키 만료 처리")
    class HappyPath {

        @Test
        @DisplayName("application/json 응답에 invalidateGuestSession: true 있으면 GUEST_SESSION 쿠키를 Max-Age=0으로 추가한다")
        void shouldExpireCookieForJsonResponseWithTrueFlag() {
            // Given
            final byte[] bodyBytes = "{\"invalidateGuestSession\": true, \"token\": \"xyz\"}".getBytes();
            final MockServerWebExchange exchange = buildExchange(MediaType.APPLICATION_JSON);
            final GatewayFilter filter = factory.apply(new GuestSessionInvalidationGatewayFilterFactory.Config());

            final GatewayFilterChain chain = buildChainWithBody(bodyBytes);

            // When
            StepVerifier.create(filter.filter(exchange, chain))
                    .verifyComplete();

            // Then
            final ResponseCookie cookie = exchange.getResponse().getCookies().getFirst("GUEST_SESSION");
            assertThat(cookie).isNotNull();
            assertThat(cookie.getMaxAge().getSeconds()).isZero();
            assertThat(cookie.getValue()).isEmpty();
            assertThat(cookie.isHttpOnly()).isTrue();
            assertThat(cookie.getSameSite()).isEqualTo("Lax");
            assertThat(cookie.getPath()).isEqualTo("/");
        }

        @Test
        @DisplayName("다른 필드가 포함된 body에서도 invalidateGuestSession: true를 감지한다")
        void shouldDetectFlagAmongOtherFields() {
            // Given
            final byte[] bodyBytes = "{\"userId\": 123, \"invalidateGuestSession\": true, \"data\": {}}".getBytes();
            final MockServerWebExchange exchange = buildExchange(MediaType.APPLICATION_JSON);
            final GatewayFilter filter = factory.apply(new GuestSessionInvalidationGatewayFilterFactory.Config());

            // When
            StepVerifier.create(filter.filter(exchange, buildChainWithBody(bodyBytes)))
                    .verifyComplete();

            // Then
            assertThat(exchange.getResponse().getCookies().getFirst("GUEST_SESSION")).isNotNull();
        }

        @Test
        @DisplayName("application/problem+json content-type도 JSON 파싱 대상으로 처리한다")
        void shouldHandleProblemJsonContentType() {
            // Given
            final byte[] bodyBytes = "{\"invalidateGuestSession\": true}".getBytes();
            final MockServerWebExchange exchange = buildExchange(MediaType.APPLICATION_PROBLEM_JSON);
            final GatewayFilter filter = factory.apply(new GuestSessionInvalidationGatewayFilterFactory.Config());

            // When
            StepVerifier.create(filter.filter(exchange, buildChainWithBody(bodyBytes)))
                    .verifyComplete();

            // Then
            assertThat(exchange.getResponse().getCookies().getFirst("GUEST_SESSION")).isNotNull();
        }
    }

    // -----------------------------------------------------------------------
    // Edge Case
    // -----------------------------------------------------------------------

    @Nested
    @DisplayName("Edge: 경계 조건")
    class EdgeCase {

        @Test
        @DisplayName("invalidateGuestSession: false이면 쿠키를 추가하지 않는다")
        void shouldNotExpireCookieWhenFlagIsFalse() {
            // Given
            final byte[] bodyBytes = "{\"invalidateGuestSession\": false}".getBytes();
            final MockServerWebExchange exchange = buildExchange(MediaType.APPLICATION_JSON);
            final GatewayFilter filter = factory.apply(new GuestSessionInvalidationGatewayFilterFactory.Config());

            // When
            StepVerifier.create(filter.filter(exchange, buildChainWithBody(bodyBytes)))
                    .verifyComplete();

            // Then
            assertThat(exchange.getResponse().getCookies().isEmpty()).isTrue();
        }

        @Test
        @DisplayName("invalidateGuestSession 필드가 없으면 쿠키를 추가하지 않는다")
        void shouldNotExpireCookieWhenFieldAbsent() {
            // Given
            final byte[] bodyBytes = "{\"data\": {}}".getBytes();
            final MockServerWebExchange exchange = buildExchange(MediaType.APPLICATION_JSON);
            final GatewayFilter filter = factory.apply(new GuestSessionInvalidationGatewayFilterFactory.Config());

            // When
            StepVerifier.create(filter.filter(exchange, buildChainWithBody(bodyBytes)))
                    .verifyComplete();

            // Then
            assertThat(exchange.getResponse().getCookies().isEmpty()).isTrue();
        }

        @Test
        @DisplayName("text/plain content-type이면 JSON 파싱 없이 body를 그대로 통과한다")
        void shouldPassThroughNonJsonContentType() {
            // Given
            final byte[] bodyBytes = "plain text body".getBytes();
            final MockServerWebExchange exchange = buildExchange(MediaType.TEXT_PLAIN);
            final GatewayFilter filter = factory.apply(new GuestSessionInvalidationGatewayFilterFactory.Config());

            // When
            StepVerifier.create(filter.filter(exchange, buildChainWithBody(bodyBytes)))
                    .verifyComplete();

            // Then
            assertThat(exchange.getResponse().getCookies().isEmpty()).isTrue();
        }

        @Test
        @DisplayName("Content-Type 헤더가 없으면 쿠키를 추가하지 않고 정상 통과한다")
        void shouldPassThroughWhenContentTypeAbsent() {
            // Given: Content-Type 없는 exchange (chain이 body를 쓰지 않음)
            final MockServerWebExchange exchange = MockServerWebExchange.from(
                    MockServerHttpRequest.post("/api/v1/auth/login").build());
            final GatewayFilter filter = factory.apply(new GuestSessionInvalidationGatewayFilterFactory.Config());
            final GatewayFilterChain chain = mock(GatewayFilterChain.class);
            when(chain.filter(any())).thenReturn(Mono.empty());

            // When
            StepVerifier.create(filter.filter(exchange, chain))
                    .verifyComplete();

            // Then
            assertThat(exchange.getResponse().getCookies().isEmpty()).isTrue();
        }
    }

    // -----------------------------------------------------------------------
    // Negative Case
    // -----------------------------------------------------------------------

    @Nested
    @DisplayName("Negative: 파싱 실패 및 이상 값")
    class NegativeCase {

        @Test
        @DisplayName("malformed JSON이면 쿠키를 추가하지 않고 body를 통과시킨다 (응답 파괴 금지)")
        void shouldPassThroughOnMalformedJson() {
            // Given
            final byte[] bodyBytes = "{\"invalidate".getBytes();
            final MockServerWebExchange exchange = buildExchange(MediaType.APPLICATION_JSON);
            final GatewayFilter filter = factory.apply(new GuestSessionInvalidationGatewayFilterFactory.Config());

            // When
            StepVerifier.create(filter.filter(exchange, buildChainWithBody(bodyBytes)))
                    .verifyComplete();

            // Then: 예외 없이 통과, 쿠키 없음
            assertThat(exchange.getResponse().getCookies().isEmpty()).isTrue();
        }
    }

    // -----------------------------------------------------------------------
    // Helper
    // -----------------------------------------------------------------------

    /**
     * 지정 Content-Type으로 Auth login 경로에 대한 MockServerWebExchange를 생성한다.
     *
     * @param contentType 응답에 설정할 Content-Type
     * @return MockServerWebExchange
     */
    private MockServerWebExchange buildExchange(final MediaType contentType) {
        final MockServerHttpRequest request = MockServerHttpRequest.post("/api/v1/auth/login").build();
        final MockServerWebExchange exchange = MockServerWebExchange.from(request);
        exchange.getResponse().getHeaders().setContentType(contentType);
        return exchange;
    }

    /**
     * chain.filter(decorated) 호출 시 decorated exchange의 response에 body를 writeWith로 기록하는
     * GatewayFilterChain mock을 반환한다.
     *
     * <p>factory.apply()가 반환한 filter는 exchange를 decorated로 mutate 한 뒤 chain.filter를 호출한다.
     * chain mock은 decorated exchange를 받아 그 response에 bytes를 write한다.</p>
     *
     * @param bodyBytes 다운스트림 응답 body
     * @return body를 write하는 GatewayFilterChain mock
     */
    private GatewayFilterChain buildChainWithBody(final byte[] bodyBytes) {
        final GatewayFilterChain chain = mock(GatewayFilterChain.class);
        when(chain.filter(any())).thenAnswer(inv -> {
            final ServerWebExchange decoratedExchange = inv.getArgument(0);
            if (bodyBytes.length == 0) {
                return Mono.empty();
            }
            final DataBuffer dataBuffer = new DefaultDataBufferFactory().wrap(bodyBytes);
            return decoratedExchange.getResponse().writeWith(Mono.just(dataBuffer));
        });
        return chain;
    }
}
