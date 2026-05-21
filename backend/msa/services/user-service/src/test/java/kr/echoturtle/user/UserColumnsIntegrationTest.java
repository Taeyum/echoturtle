package kr.echoturtle.user;

import java.time.Instant;
import java.util.UUID;
import kr.echoturtle.common.event.OutboxPublisher;
import kr.echoturtle.user.application.UserCommandService;
import kr.echoturtle.user.application.UserQueryService;
import kr.echoturtle.user.domain.AccountState;
import kr.echoturtle.user.domain.OAuthProvider;
import kr.echoturtle.user.domain.User;
import kr.echoturtle.user.domain.UserRole;
import kr.echoturtle.user.infrastructure.persistence.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * V004 Flyway 마이그레이션 + User 7컬럼 + CHECK 제약 통합 검증.
 *
 * <p>Testcontainers PostgreSQL을 사용하여 Flyway V001~V004 전체 마이그레이션 후
 * User 7컬럼(guest_id/email/profile_image_url/promoted_at/anonymized_at/last_active_at/claimed_at)
 * 저장/조회 및 3분기 CHECK 제약(GUEST/REGISTERED/익명화)을 검증한다.</p>
 *
 * @since 2026-05-16
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
        "eureka.client.enabled=false",
        "spring.cloud.discovery.enabled=false",
        "spring.cloud.compatibility-verifier.enabled=false",
        "echoturtle.event.outbox.enabled=false",
        "echoturtle.event.kafka.producer.enabled=false",
        "echoturtle.event.kafka.consumer.enabled=false",
        "spring.kafka.bootstrap-servers=localhost:29092",
        "spring.autoconfigure.exclude=" +
            "org.springframework.boot.autoconfigure.kafka.KafkaAutoConfiguration",
        "spring.main.allow-bean-definition-overriding=true"
    }
)
@Testcontainers
@Tag("integration")
@DisplayName("User 7컬럼 + Flyway V004 CHECK 제약 통합 테스트")
class UserColumnsIntegrationTest {

    @TestConfiguration
    static class TestMockConfig {
        @Bean
        OutboxPublisher outboxPublisher() {
            return mock(OutboxPublisher.class);
        }
    }

    @Container
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
        .withDatabaseName("turtle_test")
        .withUsername("test_user")
        .withPassword("test_password")
        .withReuse(true);

    @DynamicPropertySource
    static void configureDataSource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () ->
            postgres.getJdbcUrl() + "?currentSchema=user_core&reWriteBatchedInserts=true");
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.jpa.properties.hibernate.default_schema", () -> "user_core");
        registry.add("spring.flyway.schemas", () -> "user_core");
        registry.add("spring.flyway.default-schema", () -> "user_core");
    }

    @Autowired
    UserCommandService userCommandService;

    @Autowired
    UserQueryService userQueryService;

    @Autowired
    UserRepository userRepository;

    @Test
    @DisplayName("컨텍스트 로드 — Flyway V001~V004 마이그레이션이 성공한다")
    void contextLoads() {
        assertThat(this.userCommandService).isNotNull();
        assertThat(this.userRepository).isNotNull();
    }

    @Test
    @DisplayName("Happy: createGuest() — GUEST row가 7컬럼 포함 저장된다")
    void happy_createGuest_persists7Columns() {
        // when
        User guest = this.userCommandService.createGuest();

        // then — reload from DB
        User loaded = this.userRepository.findById(guest.getId()).orElseThrow();
        assertThat(loaded.getAccountState()).isEqualTo(AccountState.GUEST);
        assertThat(loaded.getRole()).isNull();
        assertThat(loaded.getGuestId()).isEqualTo(loaded.getId());
        assertThat(loaded.getEmail()).isNull();
        assertThat(loaded.getNickname()).isNull();
        assertThat(loaded.getProfileImageUrl()).isNull();
        assertThat(loaded.getPromotedAt()).isNull();
        assertThat(loaded.getAnonymizedAt()).isNull();
        assertThat(loaded.getLastActiveAt()).isNotNull();
        assertThat(loaded.getClaimedAt()).isNull();
    }

    @Test
    @DisplayName("Happy: promoteOrCreate() — REGISTERED row에 email/promotedAt이 저장된다")
    void happy_promoteOrCreate_persists7Columns() {
        // given
        User guest = this.userCommandService.createGuest();

        // when
        this.userCommandService.promoteOrCreate(
            guest.getId(), OAuthProvider.GOOGLE,
            "google_sub_v4_" + UUID.randomUUID(),
            "v4@example.com", "V4테스터"
        );

        // then — reload from DB
        User loaded = this.userRepository.findById(guest.getId()).orElseThrow();
        assertThat(loaded.getAccountState()).isEqualTo(AccountState.REGISTERED);
        assertThat(loaded.getRole()).isEqualTo(UserRole.USER);
        assertThat(loaded.getEmail()).isEqualTo("v4@example.com");
        assertThat(loaded.getNickname()).isEqualTo("V4테스터");
        assertThat(loaded.getPromotedAt()).isNotNull();
        assertThat(loaded.getLastActiveAt()).isNotNull();
        assertThat(loaded.getAnonymizedAt()).isNull();
    }

    @Test
    @DisplayName("Happy: profileImageUrl, claimedAt 필드가 DB에 영속된다")
    void happy_profileImageUrl_and_claimedAt_persisted() {
        // given
        UUID id = UUID.randomUUID();
        User user = User.newRegistered(id, "img@example.com", "이미지유저");
        user.updateProfileImageUrl("https://example.com/profile.png");
        user.markClaimed(Instant.parse("2026-05-16T00:00:00Z"));
        this.userRepository.save(user);

        // then — reload from DB
        User loaded = this.userRepository.findById(id).orElseThrow();
        assertThat(loaded.getProfileImageUrl()).isEqualTo("https://example.com/profile.png");
        assertThat(loaded.getClaimedAt()).isEqualTo(Instant.parse("2026-05-16T00:00:00Z"));
    }

    @Test
    @DisplayName("Happy: anonymize() 후 PII 필드가 null이 되고 anonymizedAt이 설정된다")
    void happy_anonymize_nullifiesPii() {
        // given
        UUID id = UUID.randomUUID();
        User user = User.newRegistered(id, "anon@example.com", "익명화유저");
        this.userRepository.save(user);

        // when
        User loaded = this.userRepository.findById(id).orElseThrow();
        loaded.anonymize();
        this.userRepository.save(loaded);

        // then — reload from DB
        User reloaded = this.userRepository.findById(id).orElseThrow();
        assertThat(reloaded.getEmail()).isNull();
        assertThat(reloaded.getNickname()).isNull();
        assertThat(reloaded.getProfileImageUrl()).isNull();
        assertThat(reloaded.getAnonymizedAt()).isNotNull();
    }

    @Test
    @DisplayName("Happy: touch() 호출 후 lastActiveAt이 DB에 갱신된다")
    void happy_touch_updatesLastActiveAt() {
        // given
        User guest = this.userCommandService.createGuest();
        Instant before = guest.getLastActiveAt();

        // when
        User loaded = this.userRepository.findById(guest.getId()).orElseThrow();
        loaded.touch();
        this.userRepository.save(loaded);

        // then
        User reloaded = this.userRepository.findById(guest.getId()).orElseThrow();
        assertThat(reloaded.getLastActiveAt()).isAfterOrEqualTo(before);
    }

    @Test
    @DisplayName("Edge: grantAdminRole() 후 role=ADMIN이 DB에 저장된다")
    void edge_grantAdminRole_persisted() {
        // given
        UUID id = UUID.randomUUID();
        User user = User.newRegistered(id, "admin@example.com", "관리자");
        this.userRepository.save(user);

        // when
        User loaded = this.userRepository.findById(id).orElseThrow();
        loaded.grantAdminRole();
        this.userRepository.save(loaded);

        // then
        User reloaded = this.userRepository.findById(id).orElseThrow();
        assertThat(reloaded.getRole()).isEqualTo(UserRole.ADMIN);
    }
}
