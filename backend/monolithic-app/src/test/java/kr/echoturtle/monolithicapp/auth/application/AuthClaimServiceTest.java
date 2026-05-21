package kr.echoturtle.monolithicapp.auth.application;

import kr.echoturtle.monolithicapp.auth.api.dto.ClaimResponse;
import kr.echoturtle.monolithicapp.auth.error.AuthErrorCode;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.common.security.GuestSessionStore;
import kr.echoturtle.monolithicapp.integration.GuestClaimedEvent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;

/**
 * {@link AuthClaimService} 단위 테스트.
 *
 * <p>GuestClaimedEvent 발행 시점이 트랜잭션 afterCommit 훅임을 검증하고,
 * 트랜잭션 없는 환경(TransactionSynchronization 미활성)에서의 동작도 확인한다.</p>
 *
 * @since 2026-05-08
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("AuthClaimService")
class AuthClaimServiceTest {

    @Mock
    private GuestSessionStore guestStore;

    @Mock
    private ApplicationEventPublisher events;

    @InjectMocks
    private AuthClaimService claimService;

    @Nested
    @DisplayName("정상 claim 처리")
    class HappyPath {

        @Test
        @DisplayName("guest cookie가 유효하면 세션을 무효화하고 afterCommit 훅을 등록한다")
        void claim_withValidCookie_invalidatesAndRegistersAfterCommit() {
            // Given
            final UUID userId = UUID.randomUUID();
            final UUID guestId = UUID.randomUUID();
            final String cookie = "guest-cookie";
            given(guestStore.resolve(cookie)).willReturn(Optional.of(guestId));
            TransactionSynchronizationManager.initSynchronization();

            try {
                // When
                final ClaimResponse response = claimService.claim(userId, cookie);

                // Then — 응답 필드 검증
                assertThat(response.userId()).isEqualTo(userId);
                assertThat(response.claimedGuestId()).isEqualTo(guestId);
                assertThat(response.invalidateGuestSession()).isTrue();

                // Then — 세션은 트랜잭션 내에서 즉시 무효화됨
                then(guestStore).should().invalidate(cookie);

                // Then — 이벤트는 아직 발행되지 않음 (afterCommit 훅 등록 상태)
                then(events).should(never()).publishEvent(any());

                // Then — afterCommit 훅 실행 시 이벤트 발행됨
                TransactionSynchronizationManager.getSynchronizations()
                        .forEach(TransactionSynchronization::afterCommit);
                then(events).should(times(1)).publishEvent(any(GuestClaimedEvent.class));

            } finally {
                TransactionSynchronizationManager.clearSynchronization();
            }
        }

        @Test
        @DisplayName("stale cookie는 성공 응답을 반환하고 side effect를 만들지 않는다")
        void claim_withStaleCookie_returnsSuccessWithoutSideEffect() {
            // Given
            final UUID userId = UUID.randomUUID();
            final String cookie = "stale-cookie";
            given(guestStore.resolve(cookie)).willReturn(Optional.empty());

            // When
            final ClaimResponse response = claimService.claim(userId, cookie);

            // Then
            assertThat(response.userId()).isEqualTo(userId);
            assertThat(response.claimedGuestId()).isNull();
            assertThat(response.invalidateGuestSession()).isTrue();
            then(events).should(never()).publishEvent(any());
            then(guestStore).should(never()).invalidate(any());
        }
    }

    @Nested
    @DisplayName("트랜잭션 롤백 시 이벤트 미발행")
    class TransactionRollback {

        @Test
        @DisplayName("afterCommit이 호출되지 않으면 이벤트가 발행되지 않는다")
        void claim_whenTransactionRolledBack_eventNotPublished() {
            // Given
            final UUID userId = UUID.randomUUID();
            final UUID guestId = UUID.randomUUID();
            final String cookie = "guest-cookie";
            given(guestStore.resolve(cookie)).willReturn(Optional.of(guestId));
            TransactionSynchronizationManager.initSynchronization();

            try {
                // When — claim 호출 후 rollback(afterCommit 미실행)
                claimService.claim(userId, cookie);

                // afterRollback만 호출 (afterCommit 호출 없음)
                TransactionSynchronizationManager.getSynchronizations()
                        .forEach(sync -> sync.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));

                // Then — 이벤트 발행 없음
                then(events).should(never()).publishEvent(any());
            } finally {
                TransactionSynchronizationManager.clearSynchronization();
            }
        }
    }

    @Nested
    @DisplayName("Edge / Negative 케이스")
    class EdgeAndNegative {

        @Test
        @DisplayName("userId가 null이면 AUTH_010 예외를 발생시킨다")
        void claim_withNullUserId_throwsTokenInvalid() {
            // When & Then
            assertThatThrownBy(() -> claimService.claim(null, "any-cookie"))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> {
                        final BusinessException be = (BusinessException) ex;
                        assertThat(be.getErrorCode()).isEqualTo(AuthErrorCode.TOKEN_INVALID);
                    });
        }

        @Test
        @DisplayName("트랜잭션 동기화가 활성화되지 않은 환경에서 guestId가 존재하면 IllegalStateException이 발생한다")
        void claim_withoutTransactionSynchronization_throwsIllegalState() {
            // Given — TransactionSynchronizationManager.initSynchronization() 미호출 상태
            final UUID userId = UUID.randomUUID();
            final UUID guestId = UUID.randomUUID();
            final String cookie = "guest-cookie";
            given(guestStore.resolve(cookie)).willReturn(Optional.of(guestId));
            // TransactionSynchronizationManager.isSynchronizationActive() == false

            // When & Then — registerSynchronization이 IllegalStateException을 던짐
            assertThatThrownBy(() -> claimService.claim(userId, cookie))
                    .isInstanceOf(IllegalStateException.class);
        }

        @Test
        @DisplayName("동일 cookie를 두 번 호출하면 두 번째는 stale로 처리되고 side effect는 한 번만 발생한다")
        void claim_calledTwice_isIdempotent() {
            // Given
            final UUID userId = UUID.randomUUID();
            final UUID guestId = UUID.randomUUID();
            final String cookie = "guest-cookie";
            given(guestStore.resolve(cookie)).willReturn(Optional.of(guestId), Optional.empty());
            TransactionSynchronizationManager.initSynchronization();

            try {
                // When
                final ClaimResponse first = claimService.claim(userId, cookie);
                // afterCommit 실행으로 이벤트 발행
                TransactionSynchronizationManager.getSynchronizations()
                        .forEach(TransactionSynchronization::afterCommit);
                TransactionSynchronizationManager.clearSynchronization();
                TransactionSynchronizationManager.initSynchronization();

                final ClaimResponse second = claimService.claim(userId, cookie);

                // Then
                assertThat(first.claimedGuestId()).isEqualTo(guestId);
                assertThat(second.claimedGuestId()).isNull();
                then(events).should(times(1)).publishEvent(any(GuestClaimedEvent.class));
                then(guestStore).should(times(1)).invalidate(cookie);
            } finally {
                TransactionSynchronizationManager.clearSynchronization();
            }
        }
    }
}
