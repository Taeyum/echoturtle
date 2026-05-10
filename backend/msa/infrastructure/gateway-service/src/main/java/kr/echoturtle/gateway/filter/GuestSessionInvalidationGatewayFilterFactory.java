package kr.echoturtle.gateway.filter;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.reactivestreams.Publisher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.cloud.gateway.filter.factory.AbstractGatewayFilterFactory;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.core.io.buffer.DataBufferUtils;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseCookie;
import org.springframework.http.server.reactive.ServerHttpResponseDecorator;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.io.IOException;
import java.time.Duration;

/**
 * Auth route의 응답 body JSON에서 {@code invalidateGuestSession: true} 필드를 감지하여
 * GUEST_SESSION 쿠키를 만료시키는 per-route GatewayFilterFactory.
 *
 * <p>v7/v10 아키텍처 contract: Auth login/claim/logout route 응답 body에
 * {@code {"invalidateGuestSession": true, ...}} 가 포함되면
 * {@code Set-Cookie: GUEST_SESSION=; Max-Age=0; HttpOnly; SameSite=Lax; Path=/} 를 추가한다.
 * response body 자체는 변경하지 않고 client에 그대로 전달한다.</p>
 *
 * <p>적용 범위: application.yml에서 Auth route에만 {@code - GuestSessionInvalidation} 필터로 명시적 등록.
 * 다른 서비스 route에는 적용하지 않아 body buffer 비용을 회피한다.</p>
 *
 * <p>Content-Type이 application/json 또는 application/problem+json인 응답에만 JSON 파싱을 수행하며,
 * 파싱 실패 시 쿠키 추가 없이 원본 body를 그대로 통과시킨다.</p>
 *
 * @since 2026-05-10
 */
@Component
public class GuestSessionInvalidationGatewayFilterFactory
        extends AbstractGatewayFilterFactory<GuestSessionInvalidationGatewayFilterFactory.Config> {

    private static final Logger log = LoggerFactory.getLogger(GuestSessionInvalidationGatewayFilterFactory.class);

    /** 응답 body JSON에서 게스트 세션 무효화 의도를 표현하는 필드 이름. */
    private static final String INVALIDATE_FIELD = "invalidateGuestSession";

    /** GUEST_SESSION 쿠키 이름. */
    private static final String GUEST_SESSION_COOKIE = "GUEST_SESSION";

    private final ObjectMapper objectMapper;

    /**
     * ObjectMapper를 주입받아 인스턴스를 생성한다.
     *
     * @param objectMapper Spring Boot auto-config ObjectMapper 빈
     */
    public GuestSessionInvalidationGatewayFilterFactory(final ObjectMapper objectMapper) {
        super(Config.class);
        this.objectMapper = objectMapper;
    }

    /**
     * 응답 body를 감시하여 {@code invalidateGuestSession: true} 발견 시 GUEST_SESSION 쿠키를 만료시키는
     * GatewayFilter를 반환한다.
     *
     * @param config 빈 설정 객체 (단순 toggle, 설정 값 없음)
     * @return body 감시 및 쿠키 만료 처리 GatewayFilter
     */
    @Override
    public GatewayFilter apply(final Config config) {
        return (exchange, chain) -> {
            final ServerHttpResponseDecorator decorated = new ServerHttpResponseDecorator(exchange.getResponse()) {
                @Override
                public Mono<Void> writeWith(final Publisher<? extends DataBuffer> body) {
                    if (!isJsonContentType(getHeaders())) {
                        return super.writeWith(body);
                    }
                    return DataBufferUtils.join(Flux.from(body))
                            .flatMap(dataBuffer -> {
                                final byte[] bytes = new byte[dataBuffer.readableByteCount()];
                                dataBuffer.read(bytes);
                                DataBufferUtils.release(dataBuffer);

                                if (shouldInvalidate(bytes)) {
                                    final ResponseCookie expiredCookie = ResponseCookie
                                            .from(GUEST_SESSION_COOKIE, "")
                                            .maxAge(Duration.ZERO)
                                            .httpOnly(true)
                                            .sameSite("Lax")
                                            .path("/")
                                            .build();
                                    addCookie(expiredCookie);
                                    log.debug("GUEST_SESSION 쿠키 만료 처리 완료.");
                                }

                                final DataBuffer newBuffer = bufferFactory().wrap(bytes);
                                return super.writeWith(Mono.just(newBuffer));
                            });
                }
            };
            return chain.filter(exchange.mutate().response(decorated).build());
        };
    }

    /**
     * JSON bytes에서 {@code invalidateGuestSession: true} 필드를 파싱하여 무효화 여부를 반환한다.
     *
     * <p>빈 body, 비-JSON body, 파싱 실패 시 {@code false}를 반환한다 (응답 파괴 금지).</p>
     *
     * @param bytes 응답 body 바이트 배열
     * @return 무효화가 필요하면 {@code true}
     */
    boolean shouldInvalidate(final byte[] bytes) {
        if (bytes.length == 0) {
            return false;
        }
        try {
            final JsonNode root = this.objectMapper.readTree(bytes);
            return root.path(INVALIDATE_FIELD).asBoolean(false);
        } catch (IOException e) {
            log.debug("응답 body JSON 파싱 실패, GUEST_SESSION invalidation skip", e);
            return false;
        }
    }

    /**
     * 응답 Content-Type이 JSON 계열인지 확인한다.
     *
     * @param headers 응답 헤더
     * @return application/json 또는 application/problem+json 이면 {@code true}
     */
    private boolean isJsonContentType(final HttpHeaders headers) {
        final MediaType contentType = headers.getContentType();
        if (contentType == null) {
            return false;
        }
        return MediaType.APPLICATION_JSON.isCompatibleWith(contentType)
                || MediaType.APPLICATION_PROBLEM_JSON.isCompatibleWith(contentType);
    }

    /**
     * 빈 설정 클래스 (단순 toggle용 — 설정 파라미터 없음).
     */
    public static class Config {
        // per-route toggle 용 빈 config
    }
}
