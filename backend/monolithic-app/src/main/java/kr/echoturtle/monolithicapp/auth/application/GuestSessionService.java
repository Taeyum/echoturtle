package kr.echoturtle.monolithicapp.auth.application;

import kr.echoturtle.monolithicapp.common.security.GuestSessionStore;
import kr.echoturtle.monolithicapp.user.application.UserService;
import kr.echoturtle.monolithicapp.user.dto.GuestProvisionCommand;
import kr.echoturtle.monolithicapp.user.dto.UserResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

/**
 * 게스트 세션 lifecycle을 관리하는 애플리케이션 서비스.
 *
 * <p>GUEST_SESSION 쿠키 value ↔ guestId 매핑 + 신규 게스트 생성을 담당한다.
 * 호출자(AuthController/GuestSessionFilter)가 Set-Cookie 응답 처리를 담당한다.</p>
 *
 * <p>설계 근거: docs/03_security.md §2.3, §9</p>
 *
 * @since 2026-04-23
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class GuestSessionService {

    private final GuestSessionStore store;
    private final UserService userService;

    /**
     * 쿠키 값으로 guestId를 조회한다.
     *
     * @param cookieValue GUEST_SESSION 쿠키 값
     * @return guestId (만료/없음이면 empty)
     */
    public Optional<UUID> resolveGuestId(final String cookieValue) {
        return this.store.resolve(cookieValue);
    }

    /**
     * 신규 게스트를 생성하고 쿠키 value를 발급한다.
     *
     * @return {@link CreatedGuest} 생성된 게스트 정보
     */
    @Transactional
    public CreatedGuest createGuest() {
        final UserResponse user = this.userService.createGuest(new GuestProvisionCommand(null));
        final String cookieValue = this.store.issueCookieValue(user.guestId());
        return new CreatedGuest(user.id(), user.guestId(), cookieValue);
    }

    /**
     * 쿠키 값에 해당하는 게스트 세션을 무효화한다.
     *
     * @param cookieValue GUEST_SESSION 쿠키 값
     */
    public void invalidate(final String cookieValue) {
        this.store.invalidate(cookieValue);
    }

}
