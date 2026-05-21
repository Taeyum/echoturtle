package kr.echoturtle.auth.application;

import java.util.Optional;
import java.util.UUID;
import kr.echoturtle.auth.application.dto.ClaimResponse;
import kr.echoturtle.auth.infrastructure.guest.GuestSessionResolver;
import kr.echoturtle.auth.infrastructure.user.ClaimResultContext;
import kr.echoturtle.auth.infrastructure.user.UserServiceClient;
import kr.echoturtle.auth.application.UserServiceUnavailableException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link AuthClaimService} 단위 테스트.
 *
 * <p>Happy:Edge:Negative = 40:30:30 비율.</p>
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("AuthClaimService 단위 테스트")
class AuthClaimServiceTest {

    @Mock
    private GuestSessionResolver guestSessionResolver;

    @Mock
    private UserServiceClient userServiceClient;

    @InjectMocks
    private AuthClaimService claimService;

    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID GUEST_ID = UUID.randomUUID();
    private static final String COOKIE_VALUE = "opaque-cookie-value";

    // ── Happy Path (40%) ─────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy Path: 정상 흡수")
    class HappyPath {

        @Test
        @DisplayName("유효한 쿠키 + user-service 성공 → claimedGuestId 포함 응답 반환")
        void claim_validCookie_returnsClaimResponse() {
            // Given
            when(guestSessionResolver.resolve(COOKIE_VALUE)).thenReturn(Optional.of(GUEST_ID));
            when(userServiceClient.claimGuest(USER_ID, GUEST_ID))
                    .thenReturn(new ClaimResultContext(USER_ID, GUEST_ID, true));

            // When
            final ClaimResponse result = claimService.claim(USER_ID, COOKIE_VALUE);

            // Then
            assertThat(result.userId()).isEqualTo(USER_ID);
            assertThat(result.claimedGuestId()).isEqualTo(GUEST_ID);
            assertThat(result.invalidateGuestSession()).isTrue();
        }

        @Test
        @DisplayName("user-service 가 invalidateGuestSession=true 반환 시 응답에 그대로 전달된다")
        void claim_userServiceReturnsInvalidate_propagatedToResponse() {
            // Given
            when(guestSessionResolver.resolve(COOKIE_VALUE)).thenReturn(Optional.of(GUEST_ID));
            when(userServiceClient.claimGuest(USER_ID, GUEST_ID))
                    .thenReturn(new ClaimResultContext(USER_ID, GUEST_ID, true));

            // When
            final ClaimResponse result = claimService.claim(USER_ID, COOKIE_VALUE);

            // Then
            assertThat(result.invalidateGuestSession()).isTrue();
        }

        @Test
        @DisplayName("claimGuest 호출 시 userId 와 guestId 가 정확히 전달된다")
        void claim_callsUserServiceWithCorrectIds() {
            // Given
            final UUID specificUserId = UUID.randomUUID();
            final UUID specificGuestId = UUID.randomUUID();
            when(guestSessionResolver.resolve(COOKIE_VALUE)).thenReturn(Optional.of(specificGuestId));
            when(userServiceClient.claimGuest(specificUserId, specificGuestId))
                    .thenReturn(new ClaimResultContext(specificUserId, specificGuestId, true));

            // When
            claimService.claim(specificUserId, COOKIE_VALUE);

            // Then
            verify(userServiceClient).claimGuest(specificUserId, specificGuestId);
        }
    }

    // ── Edge Case (30%) ──────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge Case: 경계 조건")
    class EdgeCase {

        @Test
        @DisplayName("GUEST_SESSION 쿠키 없음 (null) → stale 정리 응답, user-service 미호출")
        void claim_nullCookie_returnsStaleResponse() {
            // Given
            when(guestSessionResolver.resolve(null)).thenReturn(Optional.empty());

            // When
            final ClaimResponse result = claimService.claim(USER_ID, null);

            // Then
            assertThat(result.userId()).isEqualTo(USER_ID);
            assertThat(result.claimedGuestId()).isNull();
            assertThat(result.invalidateGuestSession()).isTrue();
            verify(userServiceClient, never()).claimGuest(any(), any());
        }

        @Test
        @DisplayName("GUEST_SESSION 쿠키 만료 (empty resolve) → stale 정리 응답, user-service 미호출")
        void claim_expiredCookie_returnsStaleResponse() {
            // Given
            when(guestSessionResolver.resolve(COOKIE_VALUE)).thenReturn(Optional.empty());

            // When
            final ClaimResponse result = claimService.claim(USER_ID, COOKIE_VALUE);

            // Then
            assertThat(result.claimedGuestId()).isNull();
            assertThat(result.invalidateGuestSession()).isTrue();
            verify(userServiceClient, never()).claimGuest(any(), any());
        }

        @Test
        @DisplayName("user-service 가 claimedGuestId=null 반환 (이미 흡수됨) → 그대로 전달")
        void claim_alreadyClaimed_nullClaimedGuestId() {
            // Given
            when(guestSessionResolver.resolve(COOKIE_VALUE)).thenReturn(Optional.of(GUEST_ID));
            when(userServiceClient.claimGuest(USER_ID, GUEST_ID))
                    .thenReturn(new ClaimResultContext(USER_ID, null, true));

            // When
            final ClaimResponse result = claimService.claim(USER_ID, COOKIE_VALUE);

            // Then
            assertThat(result.claimedGuestId()).isNull();
            assertThat(result.invalidateGuestSession()).isTrue();
        }
    }

    // ── Negative Test (30%) ──────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative Test: 실패 시나리오")
    class NegativeTest {

        @Test
        @DisplayName("user-service 503 응답 시 UserServiceUnavailableException 전파")
        void claim_userService503_throwsUnavailableException() {
            // Given
            when(guestSessionResolver.resolve(COOKIE_VALUE)).thenReturn(Optional.of(GUEST_ID));
            when(userServiceClient.claimGuest(USER_ID, GUEST_ID))
                    .thenThrow(new UserServiceUnavailableException("503 Service Unavailable"));

            // When / Then
            assertThatThrownBy(() -> claimService.claim(USER_ID, COOKIE_VALUE))
                    .isInstanceOf(UserServiceUnavailableException.class);
        }

        @Test
        @DisplayName("user-service 장애 시 guestSessionResolver 는 이미 호출된 상태")
        void claim_userServiceFails_resolverAlreadyCalled() {
            // Given
            when(guestSessionResolver.resolve(COOKIE_VALUE)).thenReturn(Optional.of(GUEST_ID));
            when(userServiceClient.claimGuest(any(), any()))
                    .thenThrow(new UserServiceUnavailableException("timeout"));

            // When / Then
            assertThatThrownBy(() -> claimService.claim(USER_ID, COOKIE_VALUE))
                    .isInstanceOf(UserServiceUnavailableException.class);
            verify(guestSessionResolver).resolve(COOKIE_VALUE);
        }

        @Test
        @DisplayName("guestSessionResolver I/O 오류 시 예외 전파")
        void claim_resolverThrows_exceptionPropagated() {
            // Given
            when(guestSessionResolver.resolve(COOKIE_VALUE))
                    .thenThrow(new RuntimeException("Redis connection failed"));

            // When / Then
            assertThatThrownBy(() -> claimService.claim(USER_ID, COOKIE_VALUE))
                    .isInstanceOf(RuntimeException.class)
                    .hasMessageContaining("Redis connection failed");
            verify(userServiceClient, never()).claimGuest(any(), any());
        }
    }
}
