package kr.echoturtle.gateway.client;

import reactor.core.publisher.Mono;

/**
 * User Service 내부 API를 호출하는 클라이언트 인터페이스.
 *
 * <p>Gateway가 게스트 컨텍스트를 해석하기 위해 사용한다.
 * 구현체는 {@code WebClient} 기반이며, User Service가 미구현된 local 환경에서는
 * stub 동작(항상 empty)을 사용한다.</p>
 *
 * @since 2026-05-10
 */
public interface UserServiceClient {

    /**
     * guest_id로 게스트 사용자를 조회한다.
     *
     * <p>User Service GET /internal/users/guest/by-guest-id/{guestId}를 호출한다.
     * 200 OK → {@link GuestUserDto}가 담긴 Mono 반환.
     * 404 Not Found → 빈 Mono 반환 (stale cookie 처리).
     * 5xx / timeout → error Mono 반환 (호출자가 503 응답 처리).</p>
     *
     * @param guestId 조회할 게스트 ID (UUIDv7 문자열)
     * @return 게스트 사용자 정보 Mono. 존재하지 않으면 empty Mono
     */
    Mono<GuestUserDto> findByGuestId(String guestId);
}
