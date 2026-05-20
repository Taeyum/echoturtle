package kr.echoturtle.user;

import java.util.UUID;
import kr.echoturtle.common.event.OutboxPublisher;
import kr.echoturtle.user.domain.UserRole;
import kr.echoturtle.user.infrastructure.persistence.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.mock;

/**
 * V007 Flyway SUPER_ADMIN bootstrap 복원 통합 검증.
 *
 * <p>Testcontainers PostgreSQL 에 V001~V007 전체 마이그레이션을 적용한 뒤
 * bootstrap email {@code cso@echoturtle.kr} 에 해당하는 사용자가 SUPER_ADMIN 으로 승격되었는지 검증한다.</p>
 *
 * <p>V007 migration SQL 은 bootstrap email 사용자가 없으면 RAISE EXCEPTION 으로 실패하므로,
 * 테스트 seed 에서 해당 email 로 ADMIN 사용자를 사전 삽입해야 한다.
 * V006.9 test seed 를 통해 ADMIN 사용자를 미리 등록한다.</p>
 *
 * @since 2026-05-19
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
                "spring.main.allow-bean-definition-overriding=true",
                "echoturtle.security.super-admin-bootstrap-emails=cso@echoturtle.kr"
        }
)
@Testcontainers
@Tag("integration")
@DisplayName("V007 SUPER_ADMIN bootstrap 복원 통합 테스트")
class V007SuperAdminRestoreIntegrationTest {

    /**
     * OutboxPublisher mock 등록 — outbox disabled 시 빈이 생성되지 않으므로 제공한다.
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
            .withDatabaseName("turtle_test_v007")
            .withUsername("test_user")
            .withPassword("test_password");

    @DynamicPropertySource
    static void configureDataSource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () ->
                postgres.getJdbcUrl() + "?currentSchema=user_core&reWriteBatchedInserts=true");
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.jpa.properties.hibernate.default_schema", () -> "user_core");
        registry.add("spring.flyway.schemas", () -> "user_core");
        registry.add("spring.flyway.default-schema", () -> "user_core");
        // V006.9 test seed 포함 — cso@echoturtle.kr ADMIN 사용자 사전 삽입 후 V007 bootstrap
        registry.add("spring.flyway.locations", () ->
                "classpath:db/migration,classpath:db/testdata");
    }

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    UserRepository userRepository;

    @Test
    @DisplayName("Happy: 컨텍스트 로드 — Flyway V001~V007 마이그레이션이 성공한다")
    void contextLoads() {
        assertThat(this.jdbcTemplate).isNotNull();
        assertThat(this.userRepository).isNotNull();
    }

    @Test
    @DisplayName("Happy: V007 적용 후 SUPER_ADMIN role row 가 1건 이상 존재한다")
    void afterV007_superAdminRowExists() {
        // when
        final Integer count = this.jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM user_core.users WHERE role = 'SUPER_ADMIN'",
                Integer.class);

        // then
        assertThat(count).isGreaterThanOrEqualTo(1);
    }

    @Test
    @DisplayName("Happy: findAll() 이 SUPER_ADMIN enum 역직렬화 오류 없이 성공한다")
    void afterV007_findAll_succeedsWithoutEnumError() {
        assertThatCode(() -> this.userRepository.findAll()).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Happy: DB 에 저장된 SUPER_ADMIN role row 가 UserRole.SUPER_ADMIN 으로 역직렬화된다")
    void afterV007_superAdminRole_deserializesCorrectly() {
        // given — bootstrap 이메일로 SUPER_ADMIN 이 승격된 사용자 조회
        final var superAdmins = this.userRepository.findAll().stream()
                .filter(u -> u.getRole() == UserRole.SUPER_ADMIN)
                .toList();

        // then
        assertThat(superAdmins).isNotEmpty();
        assertThat(superAdmins.getFirst().getRole()).isEqualTo(UserRole.SUPER_ADMIN);
    }

    @Test
    @DisplayName("Edge: ADMIN role row 는 SUPER_ADMIN 으로 변환되지 않는다 (비 bootstrap email)")
    void afterV007_nonBootstrapAdmin_remainsAdmin() {
        // given — bootstrap email 이 아닌 ADMIN 사용자 삽입
        final UUID id = UUID.randomUUID();
        this.jdbcTemplate.update("""
                INSERT INTO user_core.users
                    (id, account_state, role, nickname, email, promoted_at, last_active_at, version, created_at, updated_at)
                VALUES
                    (?, 'REGISTERED', 'ADMIN', '비부트스트랩관리자', 'other-admin@example.com', now(), now(), 0, now(), now())
                """, id);

        // when
        final var user = this.userRepository.findById(id).orElseThrow();

        // then — ADMIN 유지, SUPER_ADMIN 미승격
        assertThat(user.getRole()).isEqualTo(UserRole.ADMIN);
    }

    @Test
    @DisplayName("Edge: USER role row 는 V007 에 영향을 받지 않는다")
    void afterV007_userRole_unaffected() {
        // given
        final UUID id = UUID.randomUUID();
        this.jdbcTemplate.update("""
                INSERT INTO user_core.users
                    (id, account_state, role, nickname, email, promoted_at, last_active_at, version, created_at, updated_at)
                VALUES
                    (?, 'REGISTERED', 'USER', 'V007일반사용자', 'v007user@example.com', now(), now(), 0, now(), now())
                """, id);

        // when
        final var user = this.userRepository.findById(id).orElseThrow();

        // then
        assertThat(user.getRole()).isEqualTo(UserRole.USER);
    }
}
