package kr.echoturtle.notification.application;

import kr.echoturtle.common.domain.UuidV7Generator;
import kr.echoturtle.notification.common.InvalidPushSubscriptionException;
import kr.echoturtle.notification.common.NotificationErrorCode;
import kr.echoturtle.notification.domain.PushSubscription;
import kr.echoturtle.notification.domain.PushSubscriptionRepository;
import kr.echoturtle.notification.domain.UpsertOutcome;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * PushSubscriptionService 단위 테스트.
 *
 * <p>Clock.fixed 를 사용하여 시간 의존 로직을 결정론적으로 검증한다.
 * happy:edge:negative = 40:30:30 비율로 케이스를 배분한다.</p>
 *
 * @since 2026-05-17
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("PushSubscriptionService 단위 테스트")
class PushSubscriptionServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-05-17T12:00:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
    private static final OffsetDateTime NOW_ODT = OffsetDateTime.ofInstant(FIXED_NOW, ZoneOffset.UTC);

    private static final String VALID_ENDPOINT = "https://fcm.googleapis.com/fcm/send/test";
    private static final String VALID_P256DH = "BCVxsr7N_eNgVRqvHtD0zTZsEc6test";
    private static final String VALID_AUTH = "BTtbGtG87_test";

    @Mock
    private PushSubscriptionRepository pushSubscriptionRepository;

    @Mock
    private UuidV7Generator uuidV7Generator;

    private PushSubscriptionService service;

    @BeforeEach
    void setUp() {
        this.service = new PushSubscriptionService(
                this.pushSubscriptionRepository,
                this.uuidV7Generator,
                FIXED_CLOCK
        );
    }

    // ==============================
    // upsert
    // ==============================

    @Nested
    @DisplayName("upsert")
    class Upsert {

        @Test
        @DisplayName("Happy: 유효한 커맨드로 upsert 를 수행하고 결과를 반환한다")
        void upsert_validCommand_returnsResult() {
            // given
            final UUID newId = UUID.randomUUID();
            final UUID resultId = UUID.randomUUID();
            given(uuidV7Generator.next()).willReturn(newId);
            given(pushSubscriptionRepository.upsertByEndpoint(
                    any(), any(), any(), any(), any(), any(), any()))
                    .willReturn(new UpsertOutcome.Inserted(resultId));

            final PushSubscriptionUpsertCommand command = new PushSubscriptionUpsertCommand(
                    UUID.randomUUID(), VALID_ENDPOINT, null, VALID_P256DH, VALID_AUTH);

            // when
            final PushSubscriptionResult result = service.upsert(command);

            // then
            assertThat(result.subscriptionId()).isEqualTo(resultId);
            assertThat(result.outcome()).isInstanceOf(UpsertOutcome.Inserted.class);
        }

        @Test
        @DisplayName("Happy: Updated outcome 도 올바르게 반환된다")
        void upsert_updatedOutcome_returnsUpdatedResult() {
            // given
            final UUID newId = UUID.randomUUID();
            final UUID existingId = UUID.randomUUID();
            given(uuidV7Generator.next()).willReturn(newId);
            given(pushSubscriptionRepository.upsertByEndpoint(
                    any(), any(), any(), any(), any(), any(), any()))
                    .willReturn(new UpsertOutcome.Updated(existingId));

            final PushSubscriptionUpsertCommand command = new PushSubscriptionUpsertCommand(
                    UUID.randomUUID(), VALID_ENDPOINT, null, VALID_P256DH, VALID_AUTH);

            // when
            final PushSubscriptionResult result = service.upsert(command);

            // then
            assertThat(result.subscriptionId()).isEqualTo(existingId);
            assertThat(result.outcome()).isInstanceOf(UpsertOutcome.Updated.class);
        }

        @Test
        @DisplayName("Happy: expirationTime 이 미래 시각이면 정상 처리된다")
        void upsert_futureExpirationTime_processesNormally() {
            // given
            final UUID newId = UUID.randomUUID();
            given(uuidV7Generator.next()).willReturn(newId);
            given(pushSubscriptionRepository.upsertByEndpoint(
                    any(), any(), any(), any(), any(), any(), any()))
                    .willReturn(new UpsertOutcome.Inserted(newId));

            final long futureEpochMillis = FIXED_NOW.toEpochMilli() + 3_600_000L;
            final PushSubscriptionUpsertCommand command = new PushSubscriptionUpsertCommand(
                    UUID.randomUUID(), VALID_ENDPOINT, futureEpochMillis, VALID_P256DH, VALID_AUTH);

            // when
            final PushSubscriptionResult result = service.upsert(command);

            // then
            assertThat(result).isNotNull();
        }

        @Test
        @DisplayName("Happy: repository 에 전달되는 expiresAt 이 올바른 OffsetDateTime 으로 변환된다")
        void upsert_expirationTime_convertsToOffsetDateTime() {
            // given
            final UUID newId = UUID.randomUUID();
            given(uuidV7Generator.next()).willReturn(newId);
            given(pushSubscriptionRepository.upsertByEndpoint(
                    any(), any(), any(), any(), any(), any(), any()))
                    .willReturn(new UpsertOutcome.Inserted(newId));

            final long futureEpochMillis = FIXED_NOW.toEpochMilli() + 3_600_000L;
            final OffsetDateTime expectedExpiresAt = Instant.ofEpochMilli(futureEpochMillis).atOffset(ZoneOffset.UTC);

            final PushSubscriptionUpsertCommand command = new PushSubscriptionUpsertCommand(
                    UUID.randomUUID(), VALID_ENDPOINT, futureEpochMillis, VALID_P256DH, VALID_AUTH);

            // when
            service.upsert(command);

            // then
            @SuppressWarnings("unchecked")
            final ArgumentCaptor<OffsetDateTime> expiresAtCaptor = ArgumentCaptor.forClass(OffsetDateTime.class);
            verify(pushSubscriptionRepository).upsertByEndpoint(
                    any(), any(), any(), any(), any(), expiresAtCaptor.capture(), any());
            assertThat(expiresAtCaptor.getValue()).isEqualTo(expectedExpiresAt);
        }

        @Test
        @DisplayName("Edge: expirationTime 이 null 이면 repository 에 null expiresAt 이 전달된다")
        void upsert_nullExpirationTime_passesNullExpiresAt() {
            // given
            final UUID newId = UUID.randomUUID();
            given(uuidV7Generator.next()).willReturn(newId);
            given(pushSubscriptionRepository.upsertByEndpoint(
                    any(), any(), any(), any(), any(), any(), any()))
                    .willReturn(new UpsertOutcome.Inserted(newId));

            final PushSubscriptionUpsertCommand command = new PushSubscriptionUpsertCommand(
                    UUID.randomUUID(), VALID_ENDPOINT, null, VALID_P256DH, VALID_AUTH);

            // when
            service.upsert(command);

            // then
            @SuppressWarnings("unchecked")
            final ArgumentCaptor<OffsetDateTime> expiresAtCaptor = ArgumentCaptor.forClass(OffsetDateTime.class);
            verify(pushSubscriptionRepository).upsertByEndpoint(
                    any(), any(), any(), any(), any(), expiresAtCaptor.capture(), any());
            assertThat(expiresAtCaptor.getValue()).isNull();
        }

        @Test
        @DisplayName("Edge: URI 파싱 가능하지만 host 가 없는 endpoint 이면 NOTIF_007 을 던진다")
        void upsert_endpointWithEmptyHost_throwsNotif007() {
            // given
            final PushSubscriptionUpsertCommand command = new PushSubscriptionUpsertCommand(
                    UUID.randomUUID(), "https:///path-only", null, VALID_P256DH, VALID_AUTH);

            // when & then
            assertThatThrownBy(() -> service.upsert(command))
                    .isInstanceOf(InvalidPushSubscriptionException.class)
                    .satisfies(ex -> assertThat(((InvalidPushSubscriptionException) ex)
                            .getErrorCode().code()).isEqualTo("NOTIF_007"));
        }

        @Test
        @DisplayName("Edge: endpoint 가 ftp:// scheme 이면 NOTIF_005 를 던진다")
        void upsert_ftpSchemeEndpoint_throwsNotif005() {
            // given
            final PushSubscriptionUpsertCommand command = new PushSubscriptionUpsertCommand(
                    UUID.randomUUID(), "ftp://fcm.example.com/test", null, VALID_P256DH, VALID_AUTH);

            // when & then
            assertThatThrownBy(() -> service.upsert(command))
                    .isInstanceOf(InvalidPushSubscriptionException.class)
                    .satisfies(ex -> assertThat(((InvalidPushSubscriptionException) ex)
                            .getErrorCode().code()).isEqualTo("NOTIF_005"));
        }

        @Test
        @DisplayName("Negative: endpoint scheme 이 http 이면 NOTIF_005 를 던진다")
        void upsert_httpScheme_throwsNotif005() {
            // given
            final PushSubscriptionUpsertCommand command = new PushSubscriptionUpsertCommand(
                    UUID.randomUUID(), "http://fcm.googleapis.com/test", null, VALID_P256DH, VALID_AUTH);

            // when & then
            assertThatThrownBy(() -> service.upsert(command))
                    .isInstanceOf(InvalidPushSubscriptionException.class)
                    .satisfies(ex -> assertThat(((InvalidPushSubscriptionException) ex)
                            .getErrorCode()).isEqualTo(NotificationErrorCode.NOTIF_005));

            verify(pushSubscriptionRepository, never()).upsertByEndpoint(
                    any(), any(), any(), any(), any(), any(), any());
        }

        @Test
        @DisplayName("Negative: expirationTime 이 현재 시각보다 과거이면 NOTIF_006 을 던진다")
        void upsert_expiredExpirationTime_throwsNotif006() {
            // given
            final long pastEpochMillis = FIXED_NOW.toEpochMilli() - 1_000L;
            final PushSubscriptionUpsertCommand command = new PushSubscriptionUpsertCommand(
                    UUID.randomUUID(), VALID_ENDPOINT, pastEpochMillis, VALID_P256DH, VALID_AUTH);

            // when & then
            assertThatThrownBy(() -> service.upsert(command))
                    .isInstanceOf(InvalidPushSubscriptionException.class)
                    .satisfies(ex -> assertThat(((InvalidPushSubscriptionException) ex)
                            .getErrorCode()).isEqualTo(NotificationErrorCode.NOTIF_006));

            verify(pushSubscriptionRepository, never()).upsertByEndpoint(
                    any(), any(), any(), any(), any(), any(), any());
        }

        @Test
        @DisplayName("Negative: command 가 null 이면 NPE 를 던진다")
        void upsert_nullCommand_throwsNpe() {
            assertThatThrownBy(() -> service.upsert(null))
                    .isInstanceOf(NullPointerException.class);
        }
    }

    // ==============================
    // delete
    // ==============================

    @Nested
    @DisplayName("delete")
    class Delete {

        @Test
        @DisplayName("Happy: 본인 활성 구독이 존재하면 disable 을 호출한다")
        void delete_ownActiveSubscription_callsDisable() {
            // given
            final UUID userId = UUID.randomUUID();
            final UUID subscriptionId = UUID.randomUUID();
            final PushSubscription activeSubscription = PushSubscription.create(
                    subscriptionId, userId, VALID_ENDPOINT, VALID_P256DH, VALID_AUTH, null, NOW_ODT);
            given(pushSubscriptionRepository.findById(subscriptionId))
                    .willReturn(Optional.of(activeSubscription));

            // when
            service.delete(subscriptionId, userId);

            // then
            assertThat(activeSubscription.isActive()).isFalse();
        }

        @Test
        @DisplayName("Happy: 본인 비활성 구독은 disable 을 재호출하지 않는다 (멱등)")
        void delete_ownDisabledSubscription_isIdempotent() {
            // given
            final UUID userId = UUID.randomUUID();
            final UUID subscriptionId = UUID.randomUUID();
            final PushSubscription disabledSubscription = PushSubscription.create(
                    subscriptionId, userId, VALID_ENDPOINT, VALID_P256DH, VALID_AUTH, null, NOW_ODT);
            disabledSubscription.disable(NOW_ODT);

            given(pushSubscriptionRepository.findById(subscriptionId))
                    .willReturn(Optional.of(disabledSubscription));

            // when (예외 없이 정상 종료)
            service.delete(subscriptionId, userId);

            // then — 비활성 상태 유지
            assertThat(disabledSubscription.isActive()).isFalse();
        }

        @Test
        @DisplayName("Edge: 타인 구독이면 disable 을 호출하지 않는다 (멱등)")
        void delete_othersSubscription_doesNotDisable() {
            // given
            final UUID ownerId = UUID.randomUUID();
            final UUID requesterId = UUID.randomUUID();
            final UUID subscriptionId = UUID.randomUUID();
            final PushSubscription othersSubscription = PushSubscription.create(
                    subscriptionId, ownerId, VALID_ENDPOINT, VALID_P256DH, VALID_AUTH, null, NOW_ODT);
            given(pushSubscriptionRepository.findById(subscriptionId))
                    .willReturn(Optional.of(othersSubscription));

            // when
            service.delete(subscriptionId, requesterId);

            // then — disable 호출 없음, 구독 여전히 활성
            assertThat(othersSubscription.isActive()).isTrue();
        }

        @Test
        @DisplayName("Edge: 미존재 subscriptionId 이면 아무 동작도 하지 않는다 (멱등)")
        void delete_nonExistentSubscription_doesNothing() {
            // given
            final UUID userId = UUID.randomUUID();
            final UUID nonExistentId = UUID.randomUUID();
            given(pushSubscriptionRepository.findById(nonExistentId))
                    .willReturn(Optional.empty());

            // when (예외 없이 정상 종료)
            service.delete(nonExistentId, userId);

            // then — 예외 없음
        }

        @Test
        @DisplayName("Negative: subscriptionId 가 null 이면 NPE 를 던진다")
        void delete_nullSubscriptionId_throwsNpe() {
            // given
            final UUID userId = UUID.randomUUID();

            // when & then
            assertThatThrownBy(() -> service.delete(null, userId))
                    .isInstanceOf(NullPointerException.class);
        }

        @Test
        @DisplayName("Negative: requestUserId 가 null 이면 NPE 를 던진다")
        void delete_nullRequestUserId_throwsNpe() {
            // given
            final UUID subscriptionId = UUID.randomUUID();

            // when & then
            assertThatThrownBy(() -> service.delete(subscriptionId, null))
                    .isInstanceOf(NullPointerException.class);
        }
    }
}
