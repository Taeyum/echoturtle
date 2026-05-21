package kr.echoturtle.gateway.filter;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.UUID;

/**
 * X-Correlation-Id 헤더를 요청/응답에 전파하는 GlobalFilter.
 *
 * <p>외부 클라이언트가 {@code X-Correlation-Id}를 포함하면 그대로 전파하여 분산 추적을 지원한다.
 * 헤더가 없으면 UUID를 새로 생성하여 요청과 응답 모두에 포함한다.</p>
 *
 * <p>실행 순서: 모든 필터 중 가장 먼저 실행된다({@link Ordered#HIGHEST_PRECEDENCE} - 1).
 * {@link TrustedHeaderStrippingGlobalFilter}보다 먼저 실행하여 요청/응답 전 구간에 id를 부여한다.</p>
 *
 * @since 2026-05-10
 */
@Component
public class CorrelationIdGlobalFilter implements GlobalFilter, Ordered {

    /** 상관 ID 헤더 이름. */
    private static final String CORRELATION_ID_HEADER = "X-Correlation-Id";

    /**
     * X-Correlation-Id를 요청에 주입하고 응답에도 노출한다.
     *
     * @param exchange 현재 서버 웹 익스체인지
     * @param chain    다음 필터 체인
     * @return 처리 완료 신호
     */
    @Override
    public Mono<Void> filter(final ServerWebExchange exchange, final GatewayFilterChain chain) {
        final String correlationId = resolveCorrelationId(exchange);

        final ServerHttpRequest mutatedRequest = exchange.getRequest().mutate()
                .header(CORRELATION_ID_HEADER, correlationId)
                .build();

        return chain.filter(exchange.mutate().request(mutatedRequest).build())
                .then(Mono.fromRunnable(() ->
                        exchange.getResponse().getHeaders().set(CORRELATION_ID_HEADER, correlationId)
                ));
    }

    /**
     * 필터 실행 순서를 반환한다.
     *
     * <p>모든 Gateway 필터 중 가장 먼저 실행되어야 한다.</p>
     *
     * @return {@link Ordered#HIGHEST_PRECEDENCE} - 1
     */
    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE - 1;
    }

    /**
     * 요청에 X-Correlation-Id가 있으면 재사용하고, 없으면 UUID를 생성한다.
     *
     * @param exchange 서버 웹 익스체인지
     * @return 상관 ID 문자열
     */
    private String resolveCorrelationId(final ServerWebExchange exchange) {
        final String existing = exchange.getRequest().getHeaders().getFirst(CORRELATION_ID_HEADER);
        return (existing != null && !existing.isBlank()) ? existing : UUID.randomUUID().toString();
    }
}
