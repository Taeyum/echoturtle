package kr.echoturtle.auth.infrastructure.guest;

import java.util.Optional;
import java.util.UUID;

/**
 * GUEST_SESSION 쿠키 값에서 guestId를 추출하는 포트.
 *
 * <p>쿠키 값은 opaque 토큰이며 내부적으로 guestId UUID에 매핑된다.
 * 매핑이 없거나 만료된 경우 빈 Optional을 반환한다.</p>
 *
 * @since 2026-05-19
 */
public interface GuestSessionResolver {

    /**
     * GUEST_SESSION 쿠키 값으로 guestId를 조회한다.
     *
     * @param cookieValue GUEST_SESSION 쿠키 값 (null 또는 blank이면 빈 Optional 반환)
     * @return 매핑된 guestId (없거나 만료된 경우 empty)
     */
    Optional<UUID> resolve(String cookieValue);
}
