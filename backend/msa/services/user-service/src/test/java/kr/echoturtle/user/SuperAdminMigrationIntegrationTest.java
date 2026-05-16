package kr.echoturtle.user;

import java.util.UUID;
import kr.echoturtle.common.event.OutboxPublisher;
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
 * V005 Flyway SUPER_ADMIN 하향 변환 통합 검증.
 *
 * <p>Testcontainers PostgreSQL 에 Flyway V001~V005 전체 마이그레이션을 적용한 뒤
 * SUPER_ADMIN role row 가 잔존하지 않음을 검증하고, UserRepository.findAll() 이
 * enum 역직렬화 오류 없이 성공함을 확인한다.</p>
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
@DisplayName("V005 SUPER_ADMIN Flyway 하향 변환 통합 테스트")
class SuperAdminMigrationIntegrationTest {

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
        .withDatabaseName("turtle_test_v005")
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
    }

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    UserRepository userRepository;

    @Nested
    @DisplayName("Happy: Flyway V005 적용 후 검증")
    class AfterMigration {

        @Test
        @DisplayName("컨텍스트 로드 — Flyway V001~V005 마이그레이션이 성공한다")
        void contextLoads() {
            assertThat(SuperAdminMigrationIntegrationTest.this.jdbcTemplate).isNotNull();
            assertThat(SuperAdminMigrationIntegrationTest.this.userRepository).isNotNull();
        }

        @Test
        @DisplayName("Happy: V005 적용 후 SUPER_ADMIN role row 가 존재하지 않는다")
        void afterMigration_superAdminRowsAreDowngraded() {
            // when
            Integer count = SuperAdminMigrationIntegrationTest.this.jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM user_core.users WHERE role = 'SUPER_ADMIN'",
                Integer.class);

            // then
            assertThat(count).isZero();
        }

        @Test
        @DisplayName("Happy: findAll() 이 enum 역직렬화 오류 없이 성공한다")
        void afterMigration_findAll_succeedsWithoutEnumError() {
            // given — REGISTERED user 삽입 (role=USER, V004 3분기 제약 충족 최솟값 세팅)
            UUID id = UUID.randomUUID();
            SuperAdminMigrationIntegrationTest.this.jdbcTemplate.update(
                """
                INSERT INTO user_core.users
                    (id, account_state, role, nickname, email, promoted_at, last_active_at, version, created_at, updated_at)
                VALUES
                    (?, 'REGISTERED', 'USER', 'V005테스터', 'v005@example.com', now(), now(), 0, now(), now())
                """,
                id
            );

            // when / then — IllegalArgumentException 발생 없이 조회 성공
            assertThatCode(() ->
                SuperAdminMigrationIntegrationTest.this.userRepository.findAll()
            ).doesNotThrowAnyException();
        }
    }

    @Nested
    @DisplayName("Edge: UserRole enum 역직렬화 경계 검증")
    class EnumDeserialization {

        @Test
        @DisplayName("Edge: DB에 저장된 USER role row 가 UserRole.USER 로 역직렬화된다")
        void edge_userRole_deserializesCorrectly() {
            // given
            UUID id = UUID.randomUUID();
            SuperAdminMigrationIntegrationTest.this.jdbcTemplate.update(
                """
                INSERT INTO user_core.users
                    (id, account_state, role, nickname, email, promoted_at, last_active_at, version, created_at, updated_at)
                VALUES
                    (?, 'REGISTERED', 'USER', '역직렬화테스터', 'deser@example.com', now(), now(), 0, now(), now())
                """,
                id
            );

            // when
            var user = SuperAdminMigrationIntegrationTest.this.userRepository.findById(id).orElseThrow();

            // then
            assertThat(user.getRole()).isEqualTo(UserRole.USER);
        }

        @Test
        @DisplayName("Edge: DB에 저장된 ADMIN role row 가 UserRole.ADMIN 으로 역직렬화된다")
        void edge_adminRole_deserializesCorrectly() {
            // given
            UUID id = UUID.randomUUID();
            SuperAdminMigrationIntegrationTest.this.jdbcTemplate.update(
                """
                INSERT INTO user_core.users
                    (id, account_state, role, nickname, email, promoted_at, last_active_at, version, created_at, updated_at)
                VALUES
                    (?, 'REGISTERED', 'ADMIN', '관리자테스터', 'admin-deser@example.com', now(), now(), 0, now(), now())
                """,
                id
            );

            // when
            var user = SuperAdminMigrationIntegrationTest.this.userRepository.findById(id).orElseThrow();

            // then
            assertThat(user.getRole()).isEqualTo(UserRole.ADMIN);
        }
    }
}
