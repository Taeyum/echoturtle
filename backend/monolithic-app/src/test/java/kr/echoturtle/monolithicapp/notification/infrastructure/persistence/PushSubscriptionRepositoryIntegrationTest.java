package kr.echoturtle.monolithicapp.notification.infrastructure.persistence;

import kr.echoturtle.monolithicapp._support.AbstractIntegrationTest;
import kr.echoturtle.monolithicapp.common.persistence.UuidV7Generator;
import kr.echoturtle.monolithicapp.notification.domain.PushSubscription;
import kr.echoturtle.monolithicapp.notification.integration._support.NotificationContractTestFixtures;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 푸시 구독 repository 통합 테스트.
 *
 * <p>Testcontainers PostgreSQL 기반으로 native upsert · soft delete · partial index 를 검증한다.</p>
 *
 * @since 2026-05-07
 */
class PushSubscriptionRepositoryIntegrationTest extends AbstractIntegrationTest {

    private static final String VALID_ENDPOINT_BASE = "https://fcm.googleapis.com/fcm/send/test-";
    private static final String VALID_P256DH = "AAABBBCCC";
    private static final String VALID_AUTH = "DDDEEEFFF";

    @Autowired
    private PushSubscriptionRepository pushSubscriptionRepository;

    @Autowired
    private PushSubscriptionJpaRepository pushSubscriptionJpaRepository;

    @Autowired
    private UuidV7Generator uuidV7Generator;

    @Autowired
    private NotificationContractTestFixtures contractFixtures;

    @Autowired
    private TransactionTemplate transactionTemplate;

    private String uniqueEndpoint() {
        return VALID_ENDPOINT_BASE + UUID.randomUUID();
    }

    // =========================================================================
    // upsertByEndpoint
    // =========================================================================

    @Nested
    @DisplayName("upsertByEndpoint")
    class UpsertByEndpoint {

        @Test
        @DisplayName("신규 endpoint 삽입 시 새 id 를 반환한다")
        void upsert_newEndpoint_insertsAndReturnsId() {
            // Given
            final UUID userId = contractFixtures.createRegisteredUser();
            final UUID newId = uuidV7Generator.next();
            final String endpoint = uniqueEndpoint();
            final OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);

            // When
            final UUID savedId = pushSubscriptionRepository.upsertByEndpoint(
                    newId, userId, endpoint, VALID_P256DH, VALID_AUTH, null, now);

            // Then
            assertThat(savedId).isEqualTo(newId);
            final PushSubscription found = pushSubscriptionJpaRepository.findById(savedId).orElseThrow();
            assertThat(found.getEndpoint()).isEqualTo(endpoint);
            assertThat(found.getUserId()).isEqualTo(userId);
            assertThat(found.isActive()).isTrue();
        }

        @Test
        @DisplayName("같은 endpoint 로 upsert 시 기존 id 를 반환하고 keys 를 갱신한다")
        void upsert_sameEndpoint_updatesKeysAndReturnsExistingId() {
            // Given
            final UUID userId = contractFixtures.createRegisteredUser();
            final UUID firstId = uuidV7Generator.next();
            final String endpoint = uniqueEndpoint();
            final OffsetDateTime now1 = OffsetDateTime.now(ZoneOffset.UTC);

            pushSubscriptionRepository.upsertByEndpoint(
                    firstId, userId, endpoint, VALID_P256DH, VALID_AUTH, null, now1);

            // When — 같은 endpoint, 다른 keys
            final UUID secondId = uuidV7Generator.next();
            final String newP256dh = "ZZZYYY";
            final String newAuth = "WWWVVV";
            final OffsetDateTime now2 = now1.plusSeconds(10);

            final UUID returnedId = pushSubscriptionRepository.upsertByEndpoint(
                    secondId, userId, endpoint, newP256dh, newAuth, null, now2);

            // Then — conflict 발생하여 기존 id 반환
            assertThat(returnedId).isEqualTo(firstId);
            final PushSubscription updated = pushSubscriptionJpaRepository.findById(firstId).orElseThrow();
            assertThat(updated.getP256dh()).isEqualTo(newP256dh);
            assertThat(updated.getAuth()).isEqualTo(newAuth);
        }

        @Test
        @DisplayName("disabled 구독으로 같은 endpoint upsert 시 재활성화된다")
        void upsert_disabledEndpoint_reactivates() {
            // Given
            final UUID userId = contractFixtures.createRegisteredUser();
            final UUID existingId = uuidV7Generator.next();
            final String endpoint = uniqueEndpoint();
            final OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);

            // 삽입 후 soft delete
            pushSubscriptionRepository.upsertByEndpoint(
                    existingId, userId, endpoint, VALID_P256DH, VALID_AUTH, null, now);
            transactionTemplate.execute(status ->
                    pushSubscriptionJpaRepository.markDisabledById(existingId, now.plusSeconds(1)));

            // When — 같은 endpoint 로 재등록
            final UUID newId = uuidV7Generator.next();
            pushSubscriptionRepository.upsertByEndpoint(
                    newId, userId, endpoint, VALID_P256DH, VALID_AUTH, null, now.plusSeconds(5));

            // Then — 재활성화 (disabledAt = null)
            final PushSubscription reactivated = pushSubscriptionJpaRepository.findById(existingId).orElseThrow();
            assertThat(reactivated.isActive()).isTrue();
        }
    }

    // =========================================================================
    // markDisabled (user ownership 검증)
    // =========================================================================

    @Nested
    @DisplayName("markDisabled")
    class MarkDisabled {

        @Test
        @DisplayName("소유자가 markDisabled 호출 시 1 을 반환하고 disabledAt 이 설정된다")
        void markDisabled_owner_returns1AndSetsDisabledAt() {
            // Given
            final UUID userId = contractFixtures.createRegisteredUser();
            final UUID subId = uuidV7Generator.next();
            final String endpoint = uniqueEndpoint();
            final OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);

            pushSubscriptionRepository.upsertByEndpoint(
                    subId, userId, endpoint, VALID_P256DH, VALID_AUTH, null, now);

            // When
            final int updated = transactionTemplate.execute(status ->
                    pushSubscriptionJpaRepository.markDisabled(subId, userId, now.plusSeconds(1)));

            // Then
            assertThat(updated).isEqualTo(1);
            final PushSubscription disabled = pushSubscriptionJpaRepository.findById(subId).orElseThrow();
            assertThat(disabled.isActive()).isFalse();
        }

        @Test
        @DisplayName("타인이 markDisabled 호출 시 0 을 반환하고 구독이 변경되지 않는다 (ownership 검증)")
        void markDisabled_otherUser_returns0() {
            // Given
            final UUID ownerId = contractFixtures.createRegisteredUser();
            final UUID otherId = contractFixtures.createRegisteredUser();
            final UUID subId = uuidV7Generator.next();
            final String endpoint = uniqueEndpoint();
            final OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);

            pushSubscriptionRepository.upsertByEndpoint(
                    subId, ownerId, endpoint, VALID_P256DH, VALID_AUTH, null, now);

            // When
            final int updated = transactionTemplate.execute(status ->
                    pushSubscriptionJpaRepository.markDisabled(subId, otherId, now.plusSeconds(1)));

            // Then
            assertThat(updated).isEqualTo(0);
            assertThat(pushSubscriptionJpaRepository.findById(subId).orElseThrow().isActive()).isTrue();
        }

        @Test
        @DisplayName("이미 비활성화된 구독에 markDisabled 호출 시 0 을 반환한다 (멱등)")
        void markDisabled_alreadyDisabled_returns0() {
            // Given
            final UUID userId = contractFixtures.createRegisteredUser();
            final UUID subId = uuidV7Generator.next();
            final String endpoint = uniqueEndpoint();
            final OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);

            pushSubscriptionRepository.upsertByEndpoint(
                    subId, userId, endpoint, VALID_P256DH, VALID_AUTH, null, now);
            transactionTemplate.execute(s ->
                    pushSubscriptionJpaRepository.markDisabled(subId, userId, now.plusSeconds(1)));

            // When — 두 번째 호출
            final int updated = transactionTemplate.execute(status ->
                    pushSubscriptionJpaRepository.markDisabled(subId, userId, now.plusSeconds(2)));

            // Then
            assertThat(updated).isEqualTo(0);
        }
    }

    // =========================================================================
    // findActiveByUserId — partial index 검증
    // =========================================================================

    @Nested
    @DisplayName("findActiveByUserId (partial index)")
    class FindActiveByUserId {

        @Test
        @DisplayName("활성 구독만 반환하고 비활성 구독은 제외한다")
        void findActive_excludesDisabled() {
            // Given
            final UUID userId = contractFixtures.createRegisteredUser();
            final OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);

            final UUID activeId = uuidV7Generator.next();
            final UUID disabledId = uuidV7Generator.next();

            pushSubscriptionRepository.upsertByEndpoint(
                    activeId, userId, uniqueEndpoint(), VALID_P256DH, VALID_AUTH, null, now);
            pushSubscriptionRepository.upsertByEndpoint(
                    disabledId, userId, uniqueEndpoint(), VALID_P256DH, VALID_AUTH, null, now);

            transactionTemplate.execute(s ->
                    pushSubscriptionJpaRepository.markDisabledById(disabledId, now.plusSeconds(1)));

            // When
            final List<PushSubscription> actives =
                    pushSubscriptionJpaRepository.findActiveByUserId(userId, now.plusSeconds(2));

            // Then
            final List<UUID> ids = actives.stream().map(PushSubscription::getId).toList();
            assertThat(ids).contains(activeId);
            assertThat(ids).doesNotContain(disabledId);
        }

        @Test
        @DisplayName("만료된 구독은 findActiveByUserId 결과에서 제외한다")
        void findActive_excludesExpired() {
            // Given
            final UUID userId = contractFixtures.createRegisteredUser();
            final OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
            final OffsetDateTime expiresSoon = now.plusSeconds(5);

            final UUID expiredId = uuidV7Generator.next();
            pushSubscriptionRepository.upsertByEndpoint(
                    expiredId, userId, uniqueEndpoint(), VALID_P256DH, VALID_AUTH, expiresSoon, now);

            // When — expiresSoon 이후 시점으로 조회
            final List<PushSubscription> actives =
                    pushSubscriptionJpaRepository.findActiveByUserId(userId, expiresSoon.plusSeconds(1));

            // Then
            assertThat(actives.stream().map(PushSubscription::getId).toList())
                    .doesNotContain(expiredId);
        }

        @Test
        @DisplayName("다른 사용자의 구독은 포함하지 않는다")
        void findActive_isolatedByUserId() {
            // Given
            final UUID userId1 = contractFixtures.createRegisteredUser();
            final UUID userId2 = contractFixtures.createRegisteredUser();
            final OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);

            pushSubscriptionRepository.upsertByEndpoint(
                    uuidV7Generator.next(), userId1, uniqueEndpoint(), VALID_P256DH, VALID_AUTH, null, now);
            pushSubscriptionRepository.upsertByEndpoint(
                    uuidV7Generator.next(), userId2, uniqueEndpoint(), VALID_P256DH, VALID_AUTH, null, now);

            // When
            final List<PushSubscription> actives =
                    pushSubscriptionJpaRepository.findActiveByUserId(userId1, now.plusSeconds(1));

            // Then
            assertThat(actives).allMatch(s -> s.getUserId().equals(userId1));
        }
    }
}
