package kr.echoturtle.gateway.client;

import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Mono;

/**
 * WebClient 기반 UserServiceClient 구현체.
 *
 * <p>User Service 내부 API를 reactive하게 호출한다.
 * 모든 요청에 {@code X-Turtle-Internal-Service: gateway-service} 헤더를 부착하여
 * User Service의 {@code InternalServiceAuthFilter}가 {@code ROLE_INTERNAL_SERVICE} 권한을 부여하도록 한다.
 * 404 응답은 빈 Mono로 변환하여 stale cookie 처리를 지원한다.
 * 5xx/timeout은 error Mono를 그대로 전파하여 호출자({@link kr.echoturtle.gateway.filter.GuestContextResolverGlobalFilter})가
 * 503 ProblemDetail을 조립한다.</p>
 *
 * @since 2026-05-10
 */
public class WebClientUserServiceClient implements UserServiceClient {

    /** Gateway 서비스 식별자 — User Service internal auth 필터가 ROLE_INTERNAL_SERVICE로 인식한다. */
    private static final String INTERNAL_SERVICE_HEADER = "X-Turtle-Internal-Service";
    private static final String INTERNAL_SERVICE_VALUE = "gateway-service";

    private final WebClient webClient;

    /**
     * WebClient를 주입받아 초기화한다.
     *
     * @param webClient User Service baseUrl이 설정된 WebClient 인스턴스
     */
    public WebClientUserServiceClient(final WebClient webClient) {
        this.webClient = webClient;
    }

    /**
     * {@inheritDoc}
     *
     * <p>모든 요청에 {@code X-Turtle-Internal-Service: gateway-service} 헤더를 포함한다.
     * 404 응답은 empty Mono로 변환하고, 그 외 오류는 error Mono로 전파한다.</p>
     */
    @Override
    public Mono<GuestUserDto> findByGuestId(final String guestId) {
        return this.webClient.get()
                .uri("/internal/users/guest/by-guest-id/{guestId}", guestId)
                .header(INTERNAL_SERVICE_HEADER, INTERNAL_SERVICE_VALUE)
                .retrieve()
                .bodyToMono(GuestUserDto.class)
                .onErrorResume(
                        e -> e instanceof WebClientResponseException.NotFound,
                        e -> Mono.empty()
                );
    }
}
