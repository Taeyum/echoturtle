package kr.echoturtle.notification.infrastructure.persistence;

import kr.echoturtle.notification.domain.PushSubscription;
import kr.echoturtle.notification.domain.PushSubscriptionRepository;
import kr.echoturtle.notification.domain.UpsertOutcome;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * PushSubscription 영속화 계층 통합 테스트.
 *
 * <p>Testcontainers PostgreSQL 을 사용하여 실제 DB 환경에서 동작을 검증한다.
 * Docker 환경이 필요하므로 CI/CD 또는 로컬 Docker 활성 시 실행한다.</p>
 *
 * @since 2026-05-17
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = {
            "eureka.client.enabled=false",
            "spring.cloud.discovery.enabled=false",
            "spring.cloud.compatibility-verifier.enabled=false"
        }
)
@ActiveProfiles("integration")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
@Tag("integration")
@DisplayName("PushSubscription 영속화 통합 테스트")
class PushSubscriptionRepositoryIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("turtle_test")
            .withUsername("turtle")
            .withPassword("turtle");

    @DynamicPropertySource
    static void overrideDataSourceProps(final DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.autoconfigure.exclude", () -> "");
    }

    @Autowired
    private PushSubscriptionRepository repository;

    @Autowired
    private PushSubscriptionJpaRepository jpaRepository;

    private static final UUID USER_A = UUID.randomUUID();
    private static final UUID USER_B = UUID.randomUUID();
    private static final String ENDPOINT_1 = "https://fcm.googleapis.com/fcm/send/test-endpoint-1";
    private static final String ENDPOINT_2 = "https://fcm.googleapis.com/fcm/send/test-endpoint-2";
    private static final String P256DH = "BCVxsr7N_eNgVRqvHtD0zTZsEc6-VV-JvLexhqUzORcxaOzi6-AYWXvTBHm4bjyPjs7Vd8pZGH6SRpkNtoIAiw4=";
    private static final String AUTH = "BTtbGtG87IrJ9Q_yBGe2GA==";

    @BeforeEach
    void tearDown() {
        this.jpaRepository.deleteAll();
    }

    @Nested
    @DisplayName("upsertByEndpoint")
    class UpsertByEndpoint {

        @Test
        @DisplayName("Happy: 신규 endpoint 삽입 시 Inserted 를 반환한다")
        void upsert_newEndpoint_returnsInserted() {
            // given
            final UUID id = UUID.randomUUID();
            final OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);

            // when
            final UpsertOutcome outcome = repository.upsertByEndpoint(
                    id, USER_A, ENDPOINT_1, P256DH, AUTH, null, now);

            // then
            assertThat(outcome).isInstanceOf(UpsertOutcome.Inserted.class);
            assertThat(outcome.id()).isEqualTo(id);
        }

        @Test
        @DisplayName("Happy: 동일 endpoint 재등록 시 Updated 를 반환하고 기존 ID 를 유지한다")
        void upsert_sameEndpoint_returnsUpdatedWithOriginalId() {
            // given
            final UUID id = UUID.randomUUID();
            final OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
            repository.upsertByEndpoint(id, USER_A, ENDPOINT_1, P256DH, AUTH, null, now);

            // when
            final UUID newId = UUID.randomUUID();
            final UpsertOutcome outcome = repository.upsertByEndpoint(
                    newId, USER_A, ENDPOINT_1, "new-p256dh", "new-auth", null, now.plusSeconds(1));

            // then
            assertThat(outcome).isInstanceOf(UpsertOutcome.Updated.class);
            assertThat(outcome.id()).isEqualTo(id); // 기존 ID 유지
        }

        @Test
        @DisplayName("Edge: disabled_at 이 있는 endpoint 재등록 시 활성화(disabled_at = NULL)된다")
        void upsert_disabledEndpoint_reactivatesSubscription() {
            // given
            final UUID id = UUID.randomUUID();
            final OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
            repository.upsertByEndpoint(id, USER_A, ENDPOINT_1, P256DH, AUTH, null, now);
            repository.disableAllActiveByUserId(USER_A, now.plusSeconds(1));

            // when
            final UpsertOutcome outcome = repository.upsertByEndpoint(
                    UUID.randomUUID(), USER_A, ENDPOINT_1, P256DH, AUTH, null, now.plusSeconds(2));

            // then
            assertThat(outcome).isInstanceOf(UpsertOutcome.Updated.class);
            final Optional<PushSubscription> reactivated = repository.findActiveByEndpoint(ENDPOINT_1);
            assertThat(reactivated).isPresent();
            assertThat(reactivated.get().isActive()).isTrue();
        }

        @Test
        @DisplayName("Edge: upsert 후 version 이 1 증가한다")
        void upsert_sameEndpoint_incrementsVersion() {
            // given
            final UUID id = UUID.randomUUID();
            final OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
            repository.upsertByEndpoint(id, USER_A, ENDPOINT_1, P256DH, AUTH, null, now);

            // when
            repository.upsertByEndpoint(UUID.randomUUID(), USER_A, ENDPOINT_1, P256DH, AUTH, null, now.plusSeconds(1));

            // then
            final Optional<PushSubscription> updated = repository.findActiveByEndpoint(ENDPOINT_1);
            assertThat(updated).isPresent();
            assertThat(updated.get().getVersion()).isEqualTo(1);
        }
    }

    @Nested
    @DisplayName("findActiveByEndpoint")
    class FindActiveByEndpoint {

        @Test
        @DisplayName("Happy: 활성 구독을 endpoint 로 조회한다")
        void findActive_activeSubscription_returnsPresent() {
            // given
            final UUID id = UUID.randomUUID();
            final OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
            repository.upsertByEndpoint(id, USER_A, ENDPOINT_1, P256DH, AUTH, null, now);

            // when
            final Optional<PushSubscription> result = repository.findActiveByEndpoint(ENDPOINT_1);

            // then
            assertThat(result).isPresent();
            assertThat(result.get().getId()).isEqualTo(id);
        }

        @Test
        @DisplayName("Negative: 비활성 구독은 조회되지 않는다")
        void findActive_disabledSubscription_returnsEmpty() {
            // given
            final UUID id = UUID.randomUUID();
            final OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
            repository.upsertByEndpoint(id, USER_A, ENDPOINT_1, P256DH, AUTH, null, now);
            repository.disableAllActiveByUserId(USER_A, now.plusSeconds(1));

            // when
            final Optional<PushSubscription> result = repository.findActiveByEndpoint(ENDPOINT_1);

            // then
            assertThat(result).isEmpty();
        }

        @Test
        @DisplayName("Negative: 존재하지 않는 endpoint 는 empty 를 반환한다")
        void findActive_nonExistentEndpoint_returnsEmpty() {
            // when
            final Optional<PushSubscription> result = repository.findActiveByEndpoint("https://not-exist.example.com");

            // then
            assertThat(result).isEmpty();
        }
    }

    @Nested
    @DisplayName("findActiveByUserId")
    class FindActiveByUserId {

        @Test
        @DisplayName("Happy: 사용자의 활성 구독 목록을 반환한다")
        void findActiveByUser_hasSubscriptions_returnsList() {
            // given
            final OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
            repository.upsertByEndpoint(UUID.randomUUID(), USER_A, ENDPOINT_1, P256DH, AUTH, null, now);
            repository.upsertByEndpoint(UUID.randomUUID(), USER_A, ENDPOINT_2, P256DH, AUTH, null, now);

            // when
            final List<PushSubscription> result = repository.findActiveByUserId(USER_A);

            // then
            assertThat(result).hasSize(2);
            assertThat(result).allMatch(PushSubscription::isActive);
        }

        @Test
        @DisplayName("Negative: 구독 없는 사용자는 빈 리스트를 반환한다")
        void findActiveByUser_noSubscriptions_returnsEmptyList() {
            // when
            final List<PushSubscription> result = repository.findActiveByUserId(USER_B);

            // then
            assertThat(result).isEmpty();
        }

        @Test
        @DisplayName("Edge: 타 사용자 구독은 포함되지 않는다")
        void findActiveByUser_onlyReturnsOwnedSubscriptions() {
            // given
            final OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
            repository.upsertByEndpoint(UUID.randomUUID(), USER_A, ENDPOINT_1, P256DH, AUTH, null, now);
            repository.upsertByEndpoint(UUID.randomUUID(), USER_B, ENDPOINT_2, P256DH, AUTH, null, now);

            // when
            final List<PushSubscription> result = repository.findActiveByUserId(USER_A);

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).isOwnedBy(USER_A)).isTrue();
        }
    }

    @Nested
    @DisplayName("disableAllActiveByUserId")
    class DisableAllActiveByUserId {

        @Test
        @DisplayName("Happy: 활성 구독 2건을 일괄 비활성화한다")
        void disableAll_activeSubscriptions_disablesAll() {
            // given
            final OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
            repository.upsertByEndpoint(UUID.randomUUID(), USER_A, ENDPOINT_1, P256DH, AUTH, null, now);
            repository.upsertByEndpoint(UUID.randomUUID(), USER_A, ENDPOINT_2, P256DH, AUTH, null, now);

            // when
            final int disabled = repository.disableAllActiveByUserId(USER_A, now.plusSeconds(1));

            // then
            assertThat(disabled).isEqualTo(2);
            assertThat(repository.findActiveByUserId(USER_A)).isEmpty();
        }

        @Test
        @DisplayName("Edge: 이미 비활성화된 상태에서 재호출 시 0 row 를 반환한다 (멱등)")
        void disableAll_alreadyDisabled_returnsZero() {
            // given
            final OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
            repository.upsertByEndpoint(UUID.randomUUID(), USER_A, ENDPOINT_1, P256DH, AUTH, null, now);
            repository.disableAllActiveByUserId(USER_A, now.plusSeconds(1));

            // when
            final int secondDisable = repository.disableAllActiveByUserId(USER_A, now.plusSeconds(2));

            // then
            assertThat(secondDisable).isEqualTo(0);
        }

        @Test
        @DisplayName("Edge: 구독 없는 사용자 호출 시 0 row 를 반환한다")
        void disableAll_noSubscriptions_returnsZero() {
            // when
            final int result = repository.disableAllActiveByUserId(USER_B, OffsetDateTime.now(ZoneOffset.UTC));

            // then
            assertThat(result).isEqualTo(0);
        }

        @Test
        @DisplayName("Edge: 타 사용자 구독은 비활성화되지 않는다")
        void disableAll_onlyDisablesOwnedSubscriptions() {
            // given
            final OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
            repository.upsertByEndpoint(UUID.randomUUID(), USER_A, ENDPOINT_1, P256DH, AUTH, null, now);
            repository.upsertByEndpoint(UUID.randomUUID(), USER_B, ENDPOINT_2, P256DH, AUTH, null, now);

            // when
            repository.disableAllActiveByUserId(USER_A, now.plusSeconds(1));

            // then
            assertThat(repository.findActiveByUserId(USER_B)).hasSize(1);
        }
    }
}
