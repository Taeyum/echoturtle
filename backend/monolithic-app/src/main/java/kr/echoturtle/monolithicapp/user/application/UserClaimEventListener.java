package kr.echoturtle.monolithicapp.user.application;

import kr.echoturtle.monolithicapp.integration.GuestClaimedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * 사용자 감사 정보 이벤트 리스너.
 *
 * @since 2026-04-25
 */
@Component
@RequiredArgsConstructor
public class UserClaimEventListener {

    private final UserService userService;

    /**
     * 게스트 쿠키 흡수 감사 시각을 사용자 row에 기록한다.
     *
     * @param event 게스트 쿠키 흡수 이벤트
     */
    @EventListener
    public void onGuestClaimed(final GuestClaimedEvent event) {
        this.userService.markClaimed(event.userId(), event.claimedAt());
    }
}
