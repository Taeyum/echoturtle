package kr.echoturtle.gateway.filter;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import kr.echoturtle.gateway.client.UserServiceClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpCookie;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.net.URI;
import java.util.Optional;
import java.util.UUID;

/**
 * GUEST_SESSION 쿠키를 해석하여 User Service를 조회하고 게스트 컨텍스트 헤더를 주입하는 GlobalFilter.
 *
 * <p>v10/v21 아키텍처 기반 Gateway identity translator 역할을 수행한다.
 * AUTH_SESSION 쿠키가 있는 경우 {@link JwtAuthGlobalFilter}에 위임하고 skip한다.
 * GUEST_SESSION 쿠키가 있는 경우 User Service {@code GET /internal/users/guest/by-guest-id/{guestId}}를 호출하여
 * {@code X-User-Id}, {@code X-User-Role: USER}, {@code X-Account-State: GUEST}, {@code X-Guest-Id} 헤더를 주입한다.</p>
 *
 * <p>User Service 응답별 동작:
 * <ul>
 *   <li>200 OK: 헤더 4종 주입 후 통과</li>
 *   <li>404 Not Found: stale cookie — 헤더 주입 없이 통과 (downstream이 신규 게스트 처리)</li>
 *   <li>5xx / timeout: 503 ProblemDetail fail-fast 반환 (MVP 수용)</li>
 * </ul>
 * </p>
 *
 * <p>실행 순서: {@link TrustedHeaderStrippingGlobalFilter}(HIGHEST_PRECEDENCE) 직후,
 * {@link JwtAuthGlobalFilter}(HIGHEST_PRECEDENCE+200) 이전.</p>
 *
 * @since 2026-05-10
 */
@Component
public class GuestContextResolverGlobalFilter implements GlobalFilter, Ordered {

    private static final Logger log = LoggerFactory.getLogger(GuestContextResolverGlobalFilter.class);

    /** AUTH_SESSION 쿠키 이름 — 존재 시 JWT 필터에 위임. */
    private static final String AUTH_SESSION_COOKIE = "AUTH_SESSION";

    /** GUEST_SESSION 쿠키 이름. */
    private static final String GUEST_SESSION_COOKIE = "GUEST_SESSION";

    /** ProblemDetail 응답 타입 URI (RFC 9457). */
    private static final String PROBLEM_TYPE_SERVICE_UNAVAILABLE =
            "https://echoturtle.kr/errors/user-service-unavailable";

    private final UserServiceClient userServiceClient;
    private final ObjectMapper objectMapper;

    /**
     * UserServiceClient와 ObjectMapper를 주입받아 초기화한다.
     *
     * @param userServiceClient User Service 내부 API 클라이언트
     * @param objectMapper      ProblemDetail JSON 직렬화에 사용할 ObjectMapper
     */
    public GuestContextResolverGlobalFilter(
            final UserServiceClient userServiceClient,
            final ObjectMapper objectMapper) {
        this.userServiceClient = userServiceClient;
        this.objectMapper = objectMapper;
    }

    /**
     * GUEST_SESSION 쿠키를 해석하여 게스트 컨텍스트 헤더를 주입하거나 통과시킨다.
     *
     * <p>AUTH_SESSION 쿠키가 있으면 JWT 필터에 위임하기 위해 skip한다.</p>
     *
     * @param exchange 현재 서버 웹 익스체인지
     * @param chain    다음 필터 체인
     * @return 처리 완료 신호. User Service 5xx/timeout이면 503 응답 신호를 반환한다
     */
    @Override
    public Mono<Void> filter(final ServerWebExchange exchange, final GatewayFilterChain chain) {
        // AUTH_SESSION 있으면 JwtAuthGlobalFilter에 위임
        if (hasAuthSession(exchange)) {
            return chain.filter(exchange);
        }

        final Optional<String> guestIdOpt = extractValidatedGuestId(exchange);
        if (guestIdOpt.isEmpty()) {
            return chain.filter(exchange);
        }

        final String guestId = guestIdOpt.get();

        return this.userServiceClient.findByGuestId(guestId)
                .flatMap(guestUser -> {
                    // 200 OK: 헤더 4종 주입
                    final ServerHttpRequest mutated = exchange.getRequest().mutate()
                            .header("X-User-Id", guestUser.id())
                            .header("X-User-Role", "USER")
                            .header("X-Account-State", "GUEST")
                            .header("X-Guest-Id", guestId)
                            .build();
                    return chain.filter(exchange.mutate().request(mutated).build())
                            .then(Mono.just(Boolean.TRUE));  // Mono<Void>가 switchIfEmpty를 트리거하지 않도록 값을 유지
                })
                .switchIfEmpty(
                        // 404: stale cookie — 헤더 주입 없이 통과
                        Mono.defer(() -> {
                            log.debug("게스트 ID {}가 User Service에 존재하지 않습니다 (stale cookie). pass-through.", guestId);
                            return chain.filter(exchange).then(Mono.just(Boolean.FALSE));
                        })
                )
                .onErrorResume(e -> {
                    // 5xx / timeout: fail-fast 503
                    log.error("User Service 호출 실패 (guestId={}): {}", guestId, e.getMessage());
                    return writeServiceUnavailableResponse(exchange).then(Mono.just(Boolean.FALSE));
                })
                .then();
    }

    /**
     * 필터 실행 순서를 반환한다.
     *
     * <p>{@link TrustedHeaderStrippingGlobalFilter}(HIGHEST_PRECEDENCE) 직후,
     * {@link JwtAuthGlobalFilter}(HIGHEST_PRECEDENCE+200) 이전에 실행된다.</p>
     *
     * @return {@link Ordered#HIGHEST_PRECEDENCE} + 100
     */
    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 100;
    }

    /**
     * 요청에 AUTH_SESSION 쿠키가 있는지 확인한다.
     *
     * @param exchange 서버 웹 익스체인지
     * @return AUTH_SESSION 쿠키가 있으면 {@code true}
     */
    private boolean hasAuthSession(final ServerWebExchange exchange) {
        return exchange.getRequest().getCookies().containsKey(AUTH_SESSION_COOKIE);
    }

    /**
     * 요청 쿠키에서 GUEST_SESSION 값을 추출하여 UUID 형식을 검증한 후 반환한다.
     *
     * @param exchange 서버 웹 익스체인지
     * @return UUID 형식이 유효한 게스트 ID Optional
     */
    private Optional<String> extractValidatedGuestId(final ServerWebExchange exchange) {
        return Optional.ofNullable(exchange.getRequest().getCookies().getFirst(GUEST_SESSION_COOKIE))
                .map(HttpCookie::getValue)
                .filter(this::isValidUuid);
    }

    /**
     * 주어진 값이 UUID 형식인지 검증한다.
     *
     * @param value 검증할 문자열
     * @return UUID 형식이 유효하면 {@code true}
     */
    private boolean isValidUuid(final String value) {
        try {
            UUID.fromString(value);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /**
     * 503 Service Unavailable ProblemDetail 응답을 작성하여 반환한다.
     *
     * @param exchange 현재 서버 웹 익스체인지
     * @return 503 응답 완료 신호
     */
    private Mono<Void> writeServiceUnavailableResponse(final ServerWebExchange exchange) {
        final ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(HttpStatus.SERVICE_UNAVAILABLE);
        response.getHeaders().set(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_PROBLEM_JSON_VALUE);

        final ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(
                HttpStatus.SERVICE_UNAVAILABLE,
                "User Service를 일시적으로 사용할 수 없습니다. 잠시 후 다시 시도하세요."
        );
        problemDetail.setType(URI.create(PROBLEM_TYPE_SERVICE_UNAVAILABLE));
        problemDetail.setTitle("Service Unavailable");

        final byte[] bodyBytes = buildProblemDetailBytes(problemDetail);
        final DataBuffer buffer = response.bufferFactory().wrap(bodyBytes);
        return response.writeWith(Mono.just(buffer));
    }

    /**
     * ProblemDetail을 JSON 바이트 배열로 직렬화한다.
     *
     * @param problemDetail 직렬화할 ProblemDetail
     * @return JSON 바이트 배열. 직렬화 실패 시 빈 배열을 반환한다
     */
    private byte[] buildProblemDetailBytes(final ProblemDetail problemDetail) {
        try {
            return this.objectMapper.writeValueAsBytes(problemDetail);
        } catch (JsonProcessingException e) {
            return new byte[0];
        }
    }
}
