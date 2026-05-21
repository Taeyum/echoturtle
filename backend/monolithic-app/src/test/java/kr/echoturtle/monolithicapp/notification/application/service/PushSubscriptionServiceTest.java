package kr.echoturtle.monolithicapp.notification.application.service;

import kr.echoturtle.monolithicapp.common.persistence.UuidV7Generator;
import kr.echoturtle.monolithicapp.notification.application.dto.PushSubscriptionResult;
import kr.echoturtle.monolithicapp.notification.application.dto.PushSubscriptionUpsertCommand;
import kr.echoturtle.monolithicapp.notification.application.exception.InvalidPushSubscriptionException;
import kr.echoturtle.monolithicapp.notification.infrastructure.persistence.EndpointHasher;
import kr.echoturtle.monolithicapp.notification.infrastructure.persistence.PushSubscriptionJpaRepository;
import kr.echoturtle.monolithicapp.notification.infrastructure.persistence.PushSubscriptionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willDoNothing;
import static org.mockito.Mockito.never;

/**
 * PushSubscriptionService 단위 테스트.
 */
@ExtendWith(MockitoExtension.class)
class PushSubscriptionServiceTest {

    private static final UUID USER_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID SUBSCRIPTION_ID = UUID.fromString("00000000-0000-0000-0000-000000000010");
    private static final String VALID_ENDPOINT = "https://fcm.googleapis.com/fcm/send/abc123";
    private static final String VALID_P256DH = "AAAA";
    private static final String VALID_AUTH = "BBBB";

    @Mock
    private PushSubscriptionRepository pushSubscriptionRepository;

    @Mock
    private PushSubscriptionJpaRepository pushSubscriptionJpaRepository;

    @Mock
    private UuidV7Generator uuidV7Generator;

    @Mock
    private EndpointHasher endpointHasher;

    private Clock fixedClock;
    private PushSubscriptionService sut;

    @BeforeEach
    void setUp() {
        this.fixedClock = Clock.fixed(Instant.parse("2026-05-07T00:00:00Z"), ZoneOffset.UTC);
        this.sut = new PushSubscriptionService(
                this.pushSubscriptionRepository,
                this.pushSubscriptionJpaRepository,
                this.uuidV7Generator,
                this.fixedClock,
                this.endpointHasher
        );
    }

    // =========================================================================
    // upsert
    // =========================================================================

    @Nested
    @DisplayName("upsert")
    class Upsert {

        @Test
        @DisplayName("정상 command 로 upsert 성공 시 subscriptionId 를 반환한다")
        void upsert_validCommand_returnsSubscriptionId() {
            // Given
            given(uuidV7Generator.next()).willReturn(SUBSCRIPTION_ID);
            given(pushSubscriptionRepository.upsertByEndpoint(
                    eq(SUBSCRIPTION_ID), eq(USER_ID), eq(VALID_ENDPOINT),
                    eq(VALID_P256DH), eq(VALID_AUTH), any(), any()
            )).willReturn(SUBSCRIPTION_ID);
            given(endpointHasher.sha256(VALID_ENDPOINT)).willReturn("deadbeef");

            final PushSubscriptionUpsertCommand command = new PushSubscriptionUpsertCommand(
                    USER_ID, VALID_ENDPOINT, null, VALID_P256DH, VALID_AUTH);

            // When
            final PushSubscriptionResult result = sut.upsert(command);

            // Then
            assertThat(result.subscriptionId()).isEqualTo(SUBSCRIPTION_ID);
        }

        @Test
        @DisplayName("expirationTime 이 미래 값이면 upsert 를 성공한다")
        void upsert_futureExpirationTime_succeeds() {
            // Given
            final long futureEpochMillis = Instant.parse("2099-01-01T00:00:00Z").toEpochMilli();
            given(uuidV7Generator.next()).willReturn(SUBSCRIPTION_ID);
            given(pushSubscriptionRepository.upsertByEndpoint(
                    any(), any(), any(), any(), any(), any(), any()
            )).willReturn(SUBSCRIPTION_ID);
            given(endpointHasher.sha256(any())).willReturn("hash");

            final PushSubscriptionUpsertCommand command = new PushSubscriptionUpsertCommand(
                    USER_ID, VALID_ENDPOINT, futureEpochMillis, VALID_P256DH, VALID_AUTH);

            // When
            final PushSubscriptionResult result = sut.upsert(command);

            // Then
            assertThat(result.subscriptionId()).isEqualTo(SUBSCRIPTION_ID);
        }

        @Test
        @DisplayName("expirationTime 이 현재 시각과 같으면 InvalidPushSubscriptionException 을 던진다")
        void upsert_expirationTimeAtNow_throwsInvalidPushSubscription() {
            // Given
            final long nowEpochMillis = Instant.parse("2026-05-07T00:00:00Z").toEpochMilli();
            final PushSubscriptionUpsertCommand command = new PushSubscriptionUpsertCommand(
                    USER_ID, VALID_ENDPOINT, nowEpochMillis, VALID_P256DH, VALID_AUTH);

            // When / Then
            assertThatThrownBy(() -> sut.upsert(command))
                    .isInstanceOf(InvalidPushSubscriptionException.class)
                    .hasMessageContaining("expirationTime must be in the future");
        }

        @Test
        @DisplayName("expirationTime 이 과거 값이면 InvalidPushSubscriptionException 을 던진다")
        void upsert_pastExpirationTime_throwsInvalidPushSubscription() {
            // Given
            final long pastEpochMillis = Instant.parse("2020-01-01T00:00:00Z").toEpochMilli();
            final PushSubscriptionUpsertCommand command = new PushSubscriptionUpsertCommand(
                    USER_ID, VALID_ENDPOINT, pastEpochMillis, VALID_P256DH, VALID_AUTH);

            // When / Then
            assertThatThrownBy(() -> sut.upsert(command))
                    .isInstanceOf(InvalidPushSubscriptionException.class);
        }

        @Test
        @DisplayName("endpoint 가 http:// scheme 이면 InvalidPushSubscriptionException 을 던진다")
        void upsert_httpSchemeEndpoint_throwsInvalidPushSubscription() {
            // Given
            final PushSubscriptionUpsertCommand command = new PushSubscriptionUpsertCommand(
                    USER_ID, "http://fcm.googleapis.com/send", null, VALID_P256DH, VALID_AUTH);

            // When / Then
            assertThatThrownBy(() -> sut.upsert(command))
                    .isInstanceOf(InvalidPushSubscriptionException.class)
                    .hasMessageContaining("endpoint must use https scheme");
        }

        @Test
        @DisplayName("command 가 null 이면 NullPointerException 을 던진다")
        void upsert_nullCommand_throwsNullPointer() {
            assertThatThrownBy(() -> sut.upsert(null))
                    .isInstanceOf(NullPointerException.class);
        }
    }

    // =========================================================================
    // delete
    // =========================================================================

    @Nested
    @DisplayName("delete")
    class Delete {

        @Test
        @DisplayName("활성 구독 소프트 삭제 시 markDisabled 를 호출한다")
        void delete_activeSubscription_callsMarkDisabled() {
            // Given
            given(pushSubscriptionJpaRepository.markDisabled(
                    eq(SUBSCRIPTION_ID), eq(USER_ID), any(OffsetDateTime.class)
            )).willReturn(1);

            // When
            sut.delete(USER_ID, SUBSCRIPTION_ID);

            // Then
            then(pushSubscriptionJpaRepository).should()
                    .markDisabled(eq(SUBSCRIPTION_ID), eq(USER_ID), any(OffsetDateTime.class));
        }

        @Test
        @DisplayName("미존재 구독이면 markDisabled 가 0 을 반환해도 예외를 던지지 않는다 (멱등)")
        void delete_nonExistentSubscription_noException() {
            // Given
            given(pushSubscriptionJpaRepository.markDisabled(
                    any(), any(), any(OffsetDateTime.class)
            )).willReturn(0);

            // When / Then — 예외 없이 정상 완료
            sut.delete(USER_ID, SUBSCRIPTION_ID);
        }

        @Test
        @DisplayName("타인 소유 구독이면 markDisabled 가 0 을 반환해도 예외를 던지지 않는다 (security — idempotent)")
        void delete_notOwnedSubscription_noException() {
            // Given
            given(pushSubscriptionJpaRepository.markDisabled(
                    any(), any(), any(OffsetDateTime.class)
            )).willReturn(0);

            final UUID otherUserId = UUID.fromString("99999999-9999-9999-9999-999999999999");

            // When / Then
            sut.delete(otherUserId, SUBSCRIPTION_ID);
        }

        @Test
        @DisplayName("userId 가 null 이면 NullPointerException 을 던진다")
        void delete_nullUserId_throwsNullPointer() {
            assertThatThrownBy(() -> sut.delete(null, SUBSCRIPTION_ID))
                    .isInstanceOf(NullPointerException.class);
        }

        @Test
        @DisplayName("subscriptionId 가 null 이면 NullPointerException 을 던진다")
        void delete_nullSubscriptionId_throwsNullPointer() {
            assertThatThrownBy(() -> sut.delete(USER_ID, null))
                    .isInstanceOf(NullPointerException.class);
        }
    }
}
