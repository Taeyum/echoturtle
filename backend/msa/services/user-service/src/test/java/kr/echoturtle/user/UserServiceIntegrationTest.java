package kr.echoturtle.user;

import java.util.UUID;
import kr.echoturtle.common.event.OutboxPublisher;
import kr.echoturtle.user.application.PromoteResult;
import kr.echoturtle.user.application.UserCommandService;
import kr.echoturtle.user.application.UserQueryService;
import kr.echoturtle.user.domain.AccountState;
import kr.echoturtle.user.domain.OAuthProvider;
import kr.echoturtle.user.domain.User;
import kr.echoturtle.user.infrastructure.persistence.UserRepository;
import org.junit.jupiter.api.DisplayName;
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
 * user-service 통합 테스트.
 *
 * <p>Testcontainers PostgreSQL을 사용하여 Flyway → JPA → Repository → Service 전 계층을 검증한다.
 * {@code withReuse(true)}로 CI 외 환경에서 컨테이너를 재사용한다.</p>
 *
 * @since 2026-05-10
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
        "eureka.client.enabled=false",
        "spring.cloud.discovery.enabled=false",
        "spring.cloud.compatibility-verifier.enabled=false",
        "echoturtle.event.outbox.enabled=false",
        "echoturtle.event.kafka.producer.enabled=false",
        // application.yml 의 consumer.enabled=true 가 본 테스트 컨텍스트에 상속되면
        // KafkaConsumerConfig 가 import 되어 KafkaTemplate 의존성이 필요해진다.
        // 본 테스트는 KafkaAutoConfiguration 을 exclude + producer.enabled=false 로
        // KafkaTemplate 빈을 생성하지 않으므로 consumer 도 함께 꺼서 컨텍스트 로드 실패를 회피한다.
        "echoturtle.event.kafka.consumer.enabled=false",
        "spring.kafka.bootstrap-servers=localhost:29092",
        "spring.autoconfigure.exclude=" +
            "org.springframework.boot.autoconfigure.kafka.KafkaAutoConfiguration",
        "spring.main.allow-bean-definition-overriding=true"
    }
)
@Testcontainers
@Tag("integration")
@DisplayName("user-service 통합 테스트")
class UserServiceIntegrationTest {

    /**
     * echoturtle.event.outbox.enabled=false 시 OutboxPublisher 가 등록되지 않으므로 mock 으로 제공한다.
     * Notification 관련 JPA Repository 는 JpaScanConfig 가 @EnableJpaRepositories 로 진짜 빈을 등록하며
     * Testcontainers PostgreSQL 의 flyway V001 마이그레이션이 user_core.notifications /
     * user_core.notification_preferences 테이블을 생성하므로 추가 mock 은 불필요하다.
     */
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
    private UserCommandService userCommandService;

    @Autowired
    private UserQueryService userQueryService;

    @Autowired
    private UserRepository userRepository;

    @Test
    @DisplayName("컨텍스트 로드 — 모든 빈이 정상 등록된다")
    void contextLoads() {
        assertThat(this.userCommandService).isNotNull();
        assertThat(this.userQueryService).isNotNull();
    }

    @Test
    @DisplayName("Flyway 마이그레이션 — user_core.users 테이블이 생성된다")
    void flyway_creates_users_table() {
        assertThat(this.userRepository).isNotNull();
        long count = this.userRepository.count();
        assertThat(count).isGreaterThanOrEqualTo(0L);
    }

    @Test
    @DisplayName("Happy: createGuest → promote → findById 전체 흐름이 정상 동작한다")
    void happy_full_flow_guest_to_registered() {
        // given — 게스트 생성
        User guest = this.userCommandService.createGuest();
        UUID guestId = guest.getId();

        assertThat(guest.getAccountState()).isEqualTo(AccountState.GUEST);

        // when — 승격
        PromoteResult promoteResult = this.userCommandService.promoteOrCreate(
            guestId, OAuthProvider.GOOGLE, "google_sub_" + UUID.randomUUID(),
            "integration@example.com", "통합테스트닉네임"
        );
        assertThat(promoteResult.wasNewlyCreated()).isFalse();

        // then — 조회
        User found = this.userQueryService.findById(guestId);
        assertThat(found.getAccountState()).isEqualTo(AccountState.REGISTERED);
        assertThat(found.getNickname()).isEqualTo("통합테스트닉네임");
    }

    @Test
    @DisplayName("Happy: changeNickname이 DB에 영속된다")
    void happy_changeNickname_persisted() {
        // given
        User guest = this.userCommandService.createGuest();
        this.userCommandService.promoteOrCreate(
            guest.getId(), OAuthProvider.KAKAO, "kakao_sub_" + UUID.randomUUID(),
            "kakao@example.com", null
        );

        // when
        this.userCommandService.changeNickname(guest.getId(), "변경된닉네임");

        // then
        User found = this.userQueryService.findById(guest.getId());
        assertThat(found.getNickname()).isEqualTo("변경된닉네임");
    }
}
