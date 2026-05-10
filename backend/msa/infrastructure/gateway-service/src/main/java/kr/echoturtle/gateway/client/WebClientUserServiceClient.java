package kr.echoturtle.gateway.client;

import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Mono;

/**
 * WebClient 기반 UserServiceClient 구현체.
 *
 * <p>User Service 내부 API를 reactive하게 호출한다.
 * 404 응답은 빈 Mono로 변환하여 stale cookie 처리를 지원한다.
 * 5xx/timeout은 error Mono를 그대로 전파하여 호출자({@link kr.echoturtle.gateway.filter.GuestContextResolverGlobalFilter})가
 * 503 ProblemDetail을 조립한다.</p>
 *
 * @since 2026-05-10
 */
public class WebClientUserServiceClient implements UserServiceClient {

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
     * <p>404 응답은 empty Mono로 변환하고, 그 외 오류는 error Mono로 전파한다.</p>
     */
    @Override
    public Mono<GuestUserDto> findByGuestId(final String guestId) {
        return this.webClient.get()
                .uri("/internal/users/guest/by-guest-id/{guestId}", guestId)
                .retrieve()
                .bodyToMono(GuestUserDto.class)
                .onErrorResume(
                        e -> e instanceof WebClientResponseException.NotFound,
                        e -> Mono.empty()
                );
    }
}
