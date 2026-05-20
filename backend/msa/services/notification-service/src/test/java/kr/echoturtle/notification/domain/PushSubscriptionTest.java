package kr.echoturtle.notification.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

/**
 * PushSubscription 도메인 엔티티 단위 테스트.
 *
 * @since 2026-05-17
 */
@DisplayName("PushSubscription 도메인 단위 테스트")
class PushSubscriptionTest {

    private static final UUID ID = UUID.randomUUID();
    private static final UUID USER_ID = UUID.randomUUID();
    private static final String ENDPOINT = "https://fcm.googleapis.com/fcm/send/test";
    private static final String P256DH = "BCVxsr7N_test";
    private static final String AUTH = "BTtbGtG87_test";
    private static final OffsetDateTime NOW = OffsetDateTime.now(ZoneOffset.UTC);

    private PushSubscription createActive() {
        return PushSubscription.create(ID, USER_ID, ENDPOINT, P256DH, AUTH, null, NOW);
    }

    @Nested
    @DisplayName("create")
    class Create {

        @Test
        @DisplayName("Happy: 필수 파라미터로 활성 구독을 생성한다")
        void create_validParams_returnsActiveSubscription() {
            // when
            final PushSubscription sub = createActive();

            // then
            assertThat(sub.getId()).isEqualTo(ID);
            assertThat(sub.getUserId()).isEqualTo(USER_ID);
            assertThat(sub.getEndpoint()).isEqualTo(ENDPOINT);
            assertThat(sub.getP256dh()).isEqualTo(P256DH);
            assertThat(sub.getAuth()).isEqualTo(AUTH);
            assertThat(sub.isActive()).isTrue();
            assertThat(sub.getVersion()).isEqualTo(0);
            assertThat(sub.getFailureCount()).isEqualTo(0);
        }

        @Test
        @DisplayName("Negative: id 가 null 이면 NPE 를 던진다")
        void create_nullId_throwsNpe() {
            assertThatNullPointerException()
                    .isThrownBy(() -> PushSubscription.create(null, USER_ID, ENDPOINT, P256DH, AUTH, null, NOW))
                    .withMessageContaining("id");
        }

        @Test
        @DisplayName("Negative: userId 가 null 이면 NPE 를 던진다")
        void create_nullUserId_throwsNpe() {
            assertThatNullPointerException()
                    .isThrownBy(() -> PushSubscription.create(ID, null, ENDPOINT, P256DH, AUTH, null, NOW))
                    .withMessageContaining("userId");
        }

        @Test
        @DisplayName("Negative: endpoint 가 null 이면 NPE 를 던진다")
        void create_nullEndpoint_throwsNpe() {
            assertThatNullPointerException()
                    .isThrownBy(() -> PushSubscription.create(ID, USER_ID, null, P256DH, AUTH, null, NOW))
                    .withMessageContaining("endpoint");
        }
    }

    @Nested
    @DisplayName("disable")
    class Disable {

        @Test
        @DisplayName("Happy: 활성 구독을 비활성화한다")
        void disable_activeSubscription_setsDisabledAt() {
            // given
            final PushSubscription sub = createActive();
            final OffsetDateTime disableTime = NOW.plusSeconds(10);

            // when
            sub.disable(disableTime);

            // then
            assertThat(sub.isActive()).isFalse();
            assertThat(sub.getDisabledAt()).isEqualTo(disableTime);
            assertThat(sub.getUpdatedAt()).isEqualTo(disableTime);
        }

        @Test
        @DisplayName("Edge: 이미 비활성화된 구독에 재호출해도 disabledAt 이 변경되지 않는다 (멱등)")
        void disable_alreadyDisabled_isIdempotent() {
            // given
            final PushSubscription sub = createActive();
            final OffsetDateTime firstDisable = NOW.plusSeconds(10);
            final OffsetDateTime secondDisable = NOW.plusSeconds(20);
            sub.disable(firstDisable);

            // when
            sub.disable(secondDisable);

            // then
            assertThat(sub.getDisabledAt()).isEqualTo(firstDisable);
        }

        @Test
        @DisplayName("Negative: now 가 null 이면 NPE 를 던진다")
        void disable_nullNow_throwsNpe() {
            // given
            final PushSubscription sub = createActive();

            // then
            assertThatNullPointerException()
                    .isThrownBy(() -> sub.disable(null))
                    .withMessageContaining("now");
        }
    }

    @Nested
    @DisplayName("isActive")
    class IsActive {

        @Test
        @DisplayName("Happy: disabledAt 이 null 이면 true 를 반환한다")
        void isActive_notDisabled_returnsTrue() {
            assertThat(createActive().isActive()).isTrue();
        }

        @Test
        @DisplayName("Happy: disabledAt 이 설정되면 false 를 반환한다")
        void isActive_disabled_returnsFalse() {
            // given
            final PushSubscription sub = createActive();
            sub.disable(NOW.plusSeconds(1));

            // then
            assertThat(sub.isActive()).isFalse();
        }
    }

    @Nested
    @DisplayName("isOwnedBy")
    class IsOwnedBy {

        @Test
        @DisplayName("Happy: 소유자 ID 전달 시 true 를 반환한다")
        void isOwnedBy_owner_returnsTrue() {
            assertThat(createActive().isOwnedBy(USER_ID)).isTrue();
        }

        @Test
        @DisplayName("Negative: 다른 사용자 ID 전달 시 false 를 반환한다")
        void isOwnedBy_otherUser_returnsFalse() {
            assertThat(createActive().isOwnedBy(UUID.randomUUID())).isFalse();
        }

        @Test
        @DisplayName("Negative: null 전달 시 NPE 를 던진다")
        void isOwnedBy_null_throwsNpe() {
            assertThatNullPointerException()
                    .isThrownBy(() -> createActive().isOwnedBy(null))
                    .withMessageContaining("candidateUserId");
        }
    }

    @Nested
    @DisplayName("isExpired")
    class IsExpired {

        @Test
        @DisplayName("Happy: expiresAt 이 null 이면 false 를 반환한다 (만료 없음)")
        void isExpired_nullExpiresAt_returnsFalse() {
            // given
            final PushSubscription sub = createActive();

            // then
            assertThat(sub.isExpired(NOW.toInstant())).isFalse();
        }

        @Test
        @DisplayName("Happy: expiresAt 이 기준 시각 이후이면 false 를 반환한다")
        void isExpired_expiresAtInFuture_returnsFalse() {
            // given
            final OffsetDateTime expiresAt = NOW.plusDays(1);
            final PushSubscription sub = PushSubscription.create(ID, USER_ID, ENDPOINT, P256DH, AUTH, expiresAt, NOW);

            // then
            assertThat(sub.isExpired(NOW.toInstant())).isFalse();
        }

        @Test
        @DisplayName("Edge: expiresAt 이 기준 시각 이전이면 true 를 반환한다")
        void isExpired_expiresAtInPast_returnsTrue() {
            // given
            final OffsetDateTime expiresAt = NOW.minusDays(1);
            final PushSubscription sub = PushSubscription.create(ID, USER_ID, ENDPOINT, P256DH, AUTH, expiresAt, NOW);

            // then
            assertThat(sub.isExpired(NOW.toInstant())).isTrue();
        }

        @Test
        @DisplayName("Negative: now 가 null 이면 NPE 를 던진다")
        void isExpired_nullNow_throwsNpe() {
            final PushSubscription sub = createActive();

            assertThatNullPointerException()
                    .isThrownBy(() -> sub.isExpired((Instant) null))
                    .withMessageContaining("now");
        }
    }
}
