package kr.echoturtle.gateway.filter;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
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
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.net.URI;
import java.util.Optional;

/**
 * AUTH_SESSION 쿠키를 추출하여 JWT를 검증하고 인증 컨텍스트 헤더를 주입하는 GlobalFilter.
 *
 * <p>유효한 JWT인 경우 {@code X-User-Id}, {@code X-User-Role}, {@code X-Account-State},
 * {@code X-Auth-Source: jwt} 헤더를 다운스트림 요청에 주입한다.
 * JWT가 없으면 인증 없이 다음 필터로 통과시킨다(게스트 처리는 {@link GuestContextResolverGlobalFilter}가 담당).
 * JWT가 만료되었거나 서명이 위조된 경우 monolithic-app {@code JwtAuthFilter} 정합으로
 * anonymous 로 다운스트림에 통과시킨다 — permitAll endpoint 는 정상 응답하고, authenticated endpoint 는
 * downstream Spring Security 가 401 을 반환한다. subject claim 누락은 위조 의심이라 401 응답을 유지한다.</p>
 *
 * <p>JWT 검증은 {@link ReactiveJwtDecoder}를 통해 수행된다. auth-service JWKS endpoint 기반
 * RS256 단일 디코더({@link org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder})가 SoT이다.
 * claim 매핑: subject → {@code X-User-Id}, {@code role} claim → {@code X-User-Role},
 * {@code accountState} claim → {@code X-Account-State} (기본값 REGISTERED).</p>
 *
 * <p>실행 순서는 {@link TrustedHeaderStrippingGlobalFilter} 직후이자
 * {@link GuestContextResolverGlobalFilter} 이후다({@link Ordered#HIGHEST_PRECEDENCE} + 200).</p>
 *
 * @since 2026-05-10
 */
@Slf4j
@Component
public class JwtAuthGlobalFilter implements GlobalFilter, Ordered {

    /** AUTH_SESSION 쿠키 이름. */
    private static final String AUTH_SESSION_COOKIE = "AUTH_SESSION";

    /** JWT claim 중 사용자 역할 키. */
    private static final String CLAIM_ROLE = "role";

    /** JWT claim 중 계정 상태 키. */
    private static final String CLAIM_ACCOUNT_STATE = "accountState";

    /** 기본 계정 상태 값 — REGISTERED 사용자의 claim 누락 시 fallback. */
    private static final String DEFAULT_ACCOUNT_STATE = "REGISTERED";

    /** 기본 역할 값 — claim 누락 시 fallback. */
    private static final String DEFAULT_ROLE = "USER";

    /** ProblemDetail 응답 타입 URI (RFC 9457). */
    private static final String PROBLEM_TYPE_UNAUTHORIZED = "https://echoturtle.kr/errors/unauthorized";

    /** JWT 인증 출처 식별자. */
    private static final String AUTH_SOURCE_JWT = "jwt";

    private final ReactiveJwtDecoder jwtDecoder;
    private final ObjectMapper objectMapper;

    /**
     * ReactiveJwtDecoder와 ObjectMapper를 주입받아 초기화한다.
     *
     * @param jwtDecoder   auth-service JWKS endpoint 기반 NimbusReactiveJwtDecoder (RS256 단일)
     * @param objectMapper ProblemDetail JSON 직렬화에 사용할 ObjectMapper
     */
    public JwtAuthGlobalFilter(
            final ReactiveJwtDecoder jwtDecoder,
            final ObjectMapper objectMapper) {
        this.jwtDecoder = jwtDecoder;
        this.objectMapper = objectMapper;
    }

    /**
     * AUTH_SESSION 쿠키에서 JWT를 추출하여 검증하고, 유효한 경우 인증 헤더를 주입한다.
     *
     * @param exchange 현재 서버 웹 익스체인지
     * @param chain    다음 필터 체인
     * @return 처리 완료 신호. 위조/만료 토큰이면 401 응답 신호를 반환한다
     */
    @Override
    public Mono<Void> filter(final ServerWebExchange exchange, final GatewayFilterChain chain) {
        final Optional<String> tokenOpt = extractToken(exchange);

        if (tokenOpt.isEmpty()) {
            return chain.filter(exchange);
        }

        return this.jwtDecoder.decode(tokenOpt.get())
                .flatMap(jwt -> {
                    final String userId = jwt.getSubject();
                    final String role = jwt.getClaimAsString(CLAIM_ROLE);
                    final String accountState = jwt.getClaimAsString(CLAIM_ACCOUNT_STATE);

                    if (userId == null || userId.isBlank()) {
                        return writeUnauthorizedResponse(exchange, "userId claim이 누락되었습니다");
                    }

                    final ServerHttpRequest mutatedRequest = exchange.getRequest().mutate()
                            .header("X-User-Id", userId)
                            .header("X-User-Role", role != null ? role : DEFAULT_ROLE)
                            .header("X-Account-State", accountState != null ? accountState : DEFAULT_ACCOUNT_STATE)
                            .header("X-Auth-Source", AUTH_SOURCE_JWT)
                            .build();
                    return chain.filter(exchange.mutate().request(mutatedRequest).build());
                })
                .onErrorResume(JwtException.class, e -> {
                    log.debug("[JwtAuth] invalid token, anonymous 통과: {}", e.getMessage());
                    return chain.filter(exchange);
                });
    }

    /**
     * 필터 실행 순서를 반환한다.
     *
     * <p>{@link TrustedHeaderStrippingGlobalFilter}(HIGHEST_PRECEDENCE)와
     * {@link GuestContextResolverGlobalFilter}(HIGHEST_PRECEDENCE+100) 이후에 실행된다.</p>
     *
     * @return {@link Ordered#HIGHEST_PRECEDENCE} + 200
     */
    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 200;
    }

    /**
     * 요청 쿠키에서 AUTH_SESSION 토큰 값을 추출한다.
     *
     * @param exchange 서버 웹 익스체인지
     * @return 토큰 문자열 Optional
     */
    private Optional<String> extractToken(final ServerWebExchange exchange) {
        return Optional.ofNullable(exchange.getRequest().getCookies().getFirst(AUTH_SESSION_COOKIE))
                .map(HttpCookie::getValue);
    }

    /**
     * 401 Unauthorized ProblemDetail 응답을 작성하여 반환한다.
     *
     * @param exchange 현재 서버 웹 익스체인지
     * @param detail   오류 상세 메시지
     * @return 401 응답 완료 신호
     */
    private Mono<Void> writeUnauthorizedResponse(final ServerWebExchange exchange, final String detail) {
        final ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(HttpStatus.UNAUTHORIZED);
        response.getHeaders().set(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_PROBLEM_JSON_VALUE);

        final byte[] bodyBytes = buildProblemDetailBytes(detail);
        final DataBuffer buffer = response.bufferFactory().wrap(bodyBytes);

        return response.writeWith(Mono.just(buffer));
    }

    /**
     * RFC 9457 ProblemDetail을 JSON 바이트 배열로 직렬화한다.
     *
     * @param detail 오류 상세 설명
     * @return ProblemDetail JSON 바이트 배열. 직렬화 실패 시 빈 배열을 반환한다
     */
    private byte[] buildProblemDetailBytes(final String detail) {
        final ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, detail);
        problemDetail.setType(URI.create(PROBLEM_TYPE_UNAUTHORIZED));
        problemDetail.setTitle("Unauthorized");
        try {
            return this.objectMapper.writeValueAsBytes(problemDetail);
        } catch (JsonProcessingException e) {
            return new byte[0];
        }
    }
}
