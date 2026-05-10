package kr.echoturtle.gateway.filter;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.UUID;

/**
 * 다운스트림 응답의 2헤더 signal({@code X-Guest-Created} + {@code X-Guest-Id})을 감지하여
 * GUEST_SESSION 쿠키를 발급하는 GlobalFilter.
 *
 * <p>v8/v10 아키텍처에서 Gateway가 게스트 쿠키 발급을 단독 담당한다(ArchRule v5-5a).
 * 다운스트림(Engagement 등)이 신규 게스트 row를 생성하면 응답 헤더에
 * {@code X-Guest-Created: true} (intent flag) 와
 * {@code X-Guest-Id: <uuid>} (게스트 식별자) 두 헤더를 함께 실어 반환한다.
 * 본 필터는 두 헤더가 모두 유효할 때만 {@code Set-Cookie: GUEST_SESSION=<guest_id>} 헤더를 조립한다.</p>
 *
 * <p>Cookie 속성: HttpOnly, SameSite=Lax, Path=/, Max-Age=2592000(30일).
 * 내부 signal 헤더({@code X-Guest-Created}, {@code X-Guest-Id})는 browser 노출 금지이므로 응답에서 제거한다.</p>
 *
 * <p>실행 순서: 응답 경로에서 {@link GuestSessionInvalidationGatewayFilterFactory}보다 먼저 실행된다
 * ({@link Ordered#LOWEST_PRECEDENCE} - 20).</p>
 *
 * @since 2026-05-10
 */
@Component
public class GuestSessionIssueGlobalFilter implements GlobalFilter, Ordered {

    private static final Logger log = LoggerFactory.getLogger(GuestSessionIssueGlobalFilter.class);

    /** 다운스트림이 신규 게스트 생성 의도를 전달하는 intent flag 응답 헤더 이름. */
    private static final String GUEST_CREATED_HEADER = "X-Guest-Created";

    /** 다운스트림이 신규 게스트 식별자를 전달하는 응답 헤더 이름. */
    private static final String GUEST_ID_HEADER = "X-Guest-Id";

    /** GUEST_SESSION 쿠키 이름. */
    private static final String GUEST_SESSION_COOKIE = "GUEST_SESSION";

    /** GUEST_SESSION 쿠키 유효 기간 (30일). */
    private static final Duration GUEST_SESSION_MAX_AGE = Duration.ofDays(30);

    /**
     * 다운스트림 응답에서 X-Guest-Created + X-Guest-Id 2헤더 signal을 감지하고 GUEST_SESSION 쿠키를 발급한다.
     *
     * <p>두 헤더가 모두 존재하고 X-Guest-Id가 유효한 UUID 형식일 때만 쿠키를 발급한다.
     * 조건 불충족 시 내부 signal 헤더만 제거하고 쿠키 발급은 건너뛴다.</p>
     *
     * @param exchange 현재 서버 웹 익스체인지
     * @param chain    다음 필터 체인
     * @return 처리 완료 신호
     */
    @Override
    public Mono<Void> filter(final ServerWebExchange exchange, final GatewayFilterChain chain) {
        return chain.filter(exchange).then(Mono.fromRunnable(() -> {
            final org.springframework.http.HttpHeaders headers = exchange.getResponse().getHeaders();
            final String created = headers.getFirst(GUEST_CREATED_HEADER);
            final String guestId = headers.getFirst(GUEST_ID_HEADER);

            // intent flag가 "true"가 아니면 즉시 반환 (X-Guest-Created 헤더도 없으면 pass-through)
            if (!"true".equalsIgnoreCase(created)) {
                return;
            }

            // guestId 헤더 부재 또는 공백
            if (guestId == null || guestId.isBlank()) {
                log.warn("X-Guest-Created: true 이나 X-Guest-Id 헤더가 없습니다. 쿠키 발급을 건너뜁니다.");
                headers.remove(GUEST_CREATED_HEADER);
                return;
            }

            // UUID 형식 검증
            if (!isValidUuid(guestId)) {
                log.warn("X-Guest-Id 값이 UUID 형식이 아닙니다: {}. 쿠키 발급을 건너뜁니다.", guestId);
                headers.remove(GUEST_CREATED_HEADER);
                headers.remove(GUEST_ID_HEADER);
                return;
            }

            // 내부 signal 헤더 제거 (browser 노출 금지)
            headers.remove(GUEST_CREATED_HEADER);
            headers.remove(GUEST_ID_HEADER);

            // GUEST_SESSION 쿠키 발급
            final ResponseCookie cookie = ResponseCookie.from(GUEST_SESSION_COOKIE, guestId)
                    .httpOnly(true)
                    .sameSite("Lax")
                    .path("/")
                    .maxAge(GUEST_SESSION_MAX_AGE)
                    .build();

            exchange.getResponse().addCookie(cookie);
            log.debug("GUEST_SESSION 쿠키 발급 완료: guestId={}", guestId);
        }));
    }

    /**
     * 필터 실행 순서를 반환한다.
     *
     * @return {@link Ordered#LOWEST_PRECEDENCE} - 20
     */
    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE - 20;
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
}
