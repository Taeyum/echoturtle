package kr.echoturtle.user.application;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import kr.echoturtle.common.domain.UuidV7Generator;
import kr.echoturtle.common.event.OutboxPublisher;
import kr.echoturtle.common.web.BusinessException;
import kr.echoturtle.user.application.UserClaimService.ClaimResult;
import kr.echoturtle.user.domain.AccountState;
import kr.echoturtle.user.domain.User;
import kr.echoturtle.user.domain.UserGuestClaim;
import kr.echoturtle.user.infrastructure.persistence.UserGuestClaimRepository;
import kr.echoturtle.user.infrastructure.persistence.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link UserClaimService} 단위 테스트.
 *
 * <p>Happy:Edge:Negative = 40:30:30 비율.</p>
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("UserClaimService 단위 테스트")
class UserClaimServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private UserGuestClaimRepository guestClaimRepository;

    @Mock
    private UuidV7Generator uuidV7Generator;

    @Mock
    private OutboxPublisher outboxPublisher;

    private final Clock clock = Clock.fixed(Instant.parse("2026-05-19T00:00:00Z"), ZoneOffset.UTC);

    private UserClaimService sut;

    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID GUEST_ID = UUID.randomUUID();
    private static final UUID CLAIM_ID = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        this.sut = new UserClaimService(
                this.userRepository,
                this.guestClaimRepository,
                this.uuidV7Generator,
                this.outboxPublisher,
                this.clock
        );
    }

    // ── Happy Path (40%) ─────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy Path: 정상 흡수")
    class HappyPath {

        @Test
        @DisplayName("신규 흡수 — UserGuestClaim 저장 + Outbox 이벤트 발행 + ClaimResult 반환")
        void claim_newClaim_savesAndPublishes() {
            // Given
            final User registeredUser = registeredUser();
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(registeredUser));
            when(guestClaimRepository.findByUserIdAndGuestUserId(USER_ID, GUEST_ID)).thenReturn(Optional.empty());
            when(uuidV7Generator.next()).thenReturn(CLAIM_ID);
            when(guestClaimRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            // When
            final ClaimResult result = sut.claim(USER_ID, GUEST_ID);

            // Then
            assertThat(result.userId()).isEqualTo(USER_ID);
            assertThat(result.claimedGuestId()).isEqualTo(GUEST_ID);
            assertThat(result.invalidateGuestSession()).isTrue();
            verify(guestClaimRepository).save(any(UserGuestClaim.class));
            verify(outboxPublisher).publish(eq("UserGuestClaim"), eq(USER_ID.toString()), any(), any(), any(), any());
        }

        @Test
        @DisplayName("저장된 UserGuestClaim 의 userId, guestUserId 가 정확히 설정된다")
        void claim_savedClaim_hasCorrectIds() {
            // Given
            final User registeredUser = registeredUser();
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(registeredUser));
            when(guestClaimRepository.findByUserIdAndGuestUserId(USER_ID, GUEST_ID)).thenReturn(Optional.empty());
            when(uuidV7Generator.next()).thenReturn(CLAIM_ID);
            when(guestClaimRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            final ArgumentCaptor<UserGuestClaim> captor = ArgumentCaptor.forClass(UserGuestClaim.class);

            // When
            sut.claim(USER_ID, GUEST_ID);

            // Then
            verify(guestClaimRepository).save(captor.capture());
            assertThat(captor.getValue().getUserId()).isEqualTo(USER_ID);
            assertThat(captor.getValue().getGuestUserId()).isEqualTo(GUEST_ID);
        }

        @Test
        @DisplayName("User.markClaimed 가 호출된다 (claimedAt 갱신)")
        void claim_marksUserAsClaimed() {
            // Given
            final User registeredUser = registeredUser();
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(registeredUser));
            when(guestClaimRepository.findByUserIdAndGuestUserId(USER_ID, GUEST_ID)).thenReturn(Optional.empty());
            when(uuidV7Generator.next()).thenReturn(CLAIM_ID);
            when(guestClaimRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            // When
            sut.claim(USER_ID, GUEST_ID);

            // Then
            assertThat(registeredUser.getClaimedAt()).isNotNull();
        }
    }

    // ── Edge Case (30%) ──────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge Case: 경계 조건")
    class EdgeCase {

        @Test
        @DisplayName("이미 흡수된 경우 — idempotent 처리, UserGuestClaim 신규 저장 없음")
        void claim_alreadyClaimed_idempotent() {
            // Given
            final User registeredUser = registeredUser();
            final UserGuestClaim existingClaim = UserGuestClaim.create(UUID.randomUUID(), USER_ID, GUEST_ID);
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(registeredUser));
            when(guestClaimRepository.findByUserIdAndGuestUserId(USER_ID, GUEST_ID)).thenReturn(Optional.of(existingClaim));

            // When
            final ClaimResult result = sut.claim(USER_ID, GUEST_ID);

            // Then
            assertThat(result.userId()).isEqualTo(USER_ID);
            assertThat(result.claimedGuestId()).isEqualTo(GUEST_ID);
            assertThat(result.invalidateGuestSession()).isTrue();
            verify(guestClaimRepository, never()).save(any());
            verify(outboxPublisher, never()).publish(any(), any(), any(), any(), any(), any());
        }

        @Test
        @DisplayName("Outbox 이벤트 타입이 turtle.user.guest.claimed.v1 이다")
        void claim_publishesCorrectEventType() {
            // Given
            final User registeredUser = registeredUser();
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(registeredUser));
            when(guestClaimRepository.findByUserIdAndGuestUserId(USER_ID, GUEST_ID)).thenReturn(Optional.empty());
            when(uuidV7Generator.next()).thenReturn(CLAIM_ID);
            when(guestClaimRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            final ArgumentCaptor<kr.echoturtle.common.event.CloudEventEnvelope> envelopeCaptor =
                    ArgumentCaptor.forClass(kr.echoturtle.common.event.CloudEventEnvelope.class);

            // When
            sut.claim(USER_ID, GUEST_ID);

            // Then
            verify(outboxPublisher).publish(any(), any(), envelopeCaptor.capture(), any(), any(), any());
            assertThat(envelopeCaptor.getValue().type()).isEqualTo("turtle.user.guest.claimed.v1");
        }
    }

    // ── Negative Test (30%) ──────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative Test: 실패 시나리오")
    class NegativeTest {

        @Test
        @DisplayName("userId 사용자 없음 → USER_NOT_FOUND BusinessException")
        void claim_userNotFound_throwsBusinessException() {
            // Given
            when(userRepository.findById(USER_ID)).thenReturn(Optional.empty());

            // When / Then
            assertThatThrownBy(() -> sut.claim(USER_ID, GUEST_ID))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(UserErrorCode.USER_NOT_FOUND));
        }

        @Test
        @DisplayName("GUEST 상태 사용자가 claim 시도 → IllegalStateException")
        void claim_guestUser_throwsIllegalState() {
            // Given
            final User guestUser = User.newGuest(USER_ID, GUEST_ID);
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(guestUser));

            // When / Then
            assertThatThrownBy(() -> sut.claim(USER_ID, GUEST_ID))
                    .isInstanceOf(IllegalStateException.class);
            verify(guestClaimRepository, never()).save(any());
        }

        @Test
        @DisplayName("userId null 전달 시 NullPointerException 발생 (Fail Fast)")
        void claim_nullUserId_throwsNpe() {
            // When / Then
            assertThatThrownBy(() -> sut.claim(null, GUEST_ID))
                    .isInstanceOf(NullPointerException.class);
        }

        @Test
        @DisplayName("guestUserId null 전달 시 NullPointerException 발생 (Fail Fast)")
        void claim_nullGuestId_throwsNpe() {
            // When / Then
            assertThatThrownBy(() -> sut.claim(USER_ID, null))
                    .isInstanceOf(NullPointerException.class);
        }
    }

    // ── helpers ──────────────────────────────────────────────────────────────

    private User registeredUser() {
        return User.newRegistered(USER_ID, "user@example.com", "테스터");
    }
}
