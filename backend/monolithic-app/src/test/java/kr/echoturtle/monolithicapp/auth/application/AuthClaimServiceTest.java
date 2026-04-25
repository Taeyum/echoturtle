package kr.echoturtle.monolithicapp.auth.application;

import kr.echoturtle.monolithicapp.auth.api.dto.ClaimResponse;
import kr.echoturtle.monolithicapp.common.security.GuestSessionStore;
import kr.echoturtle.monolithicapp.integration.GuestClaimedEvent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.context.ApplicationEventPublisher;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;

@ExtendWith(MockitoExtension.class)
class AuthClaimServiceTest {

    @Mock
    private GuestSessionStore guestStore;

    @Mock
    private ApplicationEventPublisher events;

    @InjectMocks
    private AuthClaimService claimService;

    @Test
    @DisplayName("guest cookie가 유효하면 claim 감사 시각을 기록하고 세션을 무효화한다")
    void claim_withValidCookie_marksClaimedAndInvalidates() {
        final UUID userId = UUID.randomUUID();
        final UUID guestId = UUID.randomUUID();
        final String cookie = "guest-cookie";
        given(this.guestStore.resolve(cookie)).willReturn(Optional.of(guestId));

        final ClaimResponse response = this.claimService.claim(userId, cookie);

        assertThat(response.userId()).isEqualTo(userId);
        assertThat(response.claimedGuestId()).isEqualTo(guestId);
        assertThat(response.invalidateGuestSession()).isTrue();
        then(this.events).should().publishEvent(any(GuestClaimedEvent.class));
        then(this.guestStore).should().invalidate(cookie);
    }

    @Test
    @DisplayName("stale cookie는 성공 응답을 반환하고 side effect를 만들지 않는다")
    void claim_withStaleCookie_returnsSuccessWithoutSideEffect() {
        final UUID userId = UUID.randomUUID();
        final String cookie = "stale-cookie";
        given(this.guestStore.resolve(cookie)).willReturn(Optional.empty());

        final ClaimResponse response = this.claimService.claim(userId, cookie);

        assertThat(response.userId()).isEqualTo(userId);
        assertThat(response.claimedGuestId()).isNull();
        assertThat(response.invalidateGuestSession()).isTrue();
        then(this.events).should(never()).publishEvent(any());
        then(this.guestStore).should(never()).invalidate(any());
    }

    @Test
    @DisplayName("동일 cookie를 두 번 호출하면 두 번째도 성공하고 side effect는 한 번만 발생한다")
    void claim_calledTwice_isIdempotent() {
        final UUID userId = UUID.randomUUID();
        final UUID guestId = UUID.randomUUID();
        final String cookie = "guest-cookie";
        given(this.guestStore.resolve(cookie)).willReturn(Optional.of(guestId), Optional.empty());

        final ClaimResponse first = this.claimService.claim(userId, cookie);
        final ClaimResponse second = this.claimService.claim(userId, cookie);

        assertThat(first.claimedGuestId()).isEqualTo(guestId);
        assertThat(second.claimedGuestId()).isNull();
        assertThat(second.invalidateGuestSession()).isTrue();
        then(this.events).should(times(1)).publishEvent(any(GuestClaimedEvent.class));
        then(this.guestStore).should(times(1)).invalidate(cookie);
    }
}
