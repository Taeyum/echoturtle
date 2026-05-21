package kr.echoturtle.gateway.filter;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Locale;

/**
 * 외부 진입 요청에서 내부 신뢰 헤더를 제거하는 GlobalFilter.
 *
 * <p>악의적 클라이언트가 {@code X-User-Id}, {@code X-User-Role}, {@code X-Account-State},
 * {@code X-Auth-Source}, {@code X-Guest-Id}, {@code X-Internal-*} 헤더를 위조 주입하여
 * 인증을 우회하는 것을 방지한다.
 * 모든 필터 중 가장 먼저 실행되어야 하며({@link Ordered#HIGHEST_PRECEDENCE}),
 * 이후 {@link JwtAuthGlobalFilter}가 검증 완료 후 동일 헤더를 재주입한다.</p>
 *
 * <p>신뢰 헤더 컨트랙트는 {@code common-security} 모듈의 {@code TrustedHeaders} 상수와 정합한다:
 * {@code X-User-Id}, {@code X-User-Role}, {@code X-Account-State}, {@code X-Guest-Id}.
 * 추가로 {@code X-Auth-Source}와 {@code X-Internal-} prefix 헤더도 strip 대상이다.</p>
 *
 * @since 2026-05-10
 */
@Component
public class TrustedHeaderStrippingGlobalFilter implements GlobalFilter, Ordered {

    /**
     * 외부 요청에서 정확히 이름이 일치하는 경우 제거할 내부 신뢰 헤더 목록.
     *
     * <p>Spring Cloud Gateway의 {@code ServerHttpRequest.mutate().headers().remove()}는
     * case-insensitive 헤더 비교를 수행하므로 대소문자 변형도 함께 제거된다.</p>
     */
    private static final List<String> TRUSTED_HEADERS = List.of(
            "X-User-Id",
            "X-User-Role",
            "X-Account-State",
            "X-Auth-Source",
            "X-Guest-Id"
    );

    /** {@code X-Internal-} prefix 헤더를 strip하기 위한 소문자 prefix 상수. */
    private static final String INTERNAL_HEADER_PREFIX_LOWER = "x-internal-";

    /**
     * 인바운드 요청에서 신뢰 헤더와 X-Internal-* prefix 헤더를 제거하고 다음 필터로 전달한다.
     *
     * @param exchange 현재 서버 웹 익스체인지
     * @param chain    다음 필터 체인
     * @return 처리 완료 신호
     */
    @Override
    public Mono<Void> filter(final ServerWebExchange exchange, final GatewayFilterChain chain) {
        final ServerHttpRequest mutatedRequest = exchange.getRequest()
                .mutate()
                .headers(headers -> {
                    TRUSTED_HEADERS.forEach(headers::remove);
                    headers.keySet().stream()
                            .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(INTERNAL_HEADER_PREFIX_LOWER))
                            .toList()
                            .forEach(headers::remove);
                })
                .build();

        return chain.filter(exchange.mutate().request(mutatedRequest).build());
    }

    /**
     * 필터 실행 순서를 반환한다.
     *
     * <p>가장 먼저 실행되어야 하므로 {@link Ordered#HIGHEST_PRECEDENCE}를 반환한다.</p>
     *
     * @return {@link Ordered#HIGHEST_PRECEDENCE}
     */
    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }
}
