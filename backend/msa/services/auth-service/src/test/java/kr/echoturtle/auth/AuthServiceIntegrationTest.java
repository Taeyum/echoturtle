package kr.echoturtle.auth;

import java.util.UUID;
import kr.echoturtle.auth.domain.RefreshTokenFamily;
import kr.echoturtle.auth.infrastructure.kafka.AuthEventPublisher;
import kr.echoturtle.auth.infrastructure.persistence.RefreshTokenFamilyRepository;
import kr.echoturtle.auth.infrastructure.persistence.RefreshTokenStore;
import kr.echoturtle.auth.infrastructure.user.UserServiceClient;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * auth-service 컨텍스트 로딩 + Flyway 마이그레이션 통합 테스트.
 *
 * <p>Testcontainers PostgreSQL 로 실제 DB 커넥션과 Flyway 마이그레이션을 검증한다.
 * Redis, Kafka, UserServiceClient 는 이 테스트 범위 외이므로 MockBean 으로 대체한다.</p>
 *
 * @since 2026-05-10
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration,"
                        + "org.springframework.boot.autoconfigure.data.redis.RedisRepositoriesAutoConfiguration",
                "spring.cloud.discovery.enabled=false",
                "spring.cloud.compatibility-verifier.enabled=false",
                "eureka.client.enabled=false",
                "echoturtle.event.outbox.enabled=false",
                "echoturtle.event.kafka.producer.enabled=false",
                "spring.kafka.bootstrap-servers=localhost:9999",
                "cookie.secure=false",
                "app.security.jwt.issuer=http://auth-service:8080",
                "app.security.jwt.audience=turtle-api",
                "app.security.jwt.kid=test-key",
                "app.security.jwt.access-ttl-seconds=3600",
                "app.security.jwt.refresh-ttl-seconds=1209600"
        }
)
@Testcontainers
@ActiveProfiles("test")
@Tag("integration")
class AuthServiceIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("turtle_test")
            .withUsername("auth_user")
            .withPassword("test")
            .withInitScript("db/init-test-schema.sql")
            .withReuse(true);

    /** Redis 비활성화 시 StringRedisTemplate 이 없으므로 MockBean 으로 대체한다. */
    @MockBean
    RefreshTokenStore refreshTokenStore;

    /** Outbox 비활성화 시 OutboxPublisher 이 없으므로 MockBean 으로 대체한다. */
    @MockBean
    AuthEventPublisher authEventPublisher;

    /** user-service 내부 API 는 이 테스트 범위 외이므로 MockBean 으로 대체한다. */
    @MockBean
    UserServiceClient userServiceClient;

    @Autowired
    RefreshTokenFamilyRepository familyRepository;

    @DynamicPropertySource
    static void configureProperties(final DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () ->
                postgres.getJdbcUrl() + "?currentSchema=auth&reWriteBatchedInserts=true");
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.jpa.properties.hibernate.default_schema", () -> "auth");
        registry.add("spring.flyway.schemas", () -> "auth");
        registry.add("spring.flyway.default-schema", () -> "auth");
    }

    @Test
    @DisplayName("Spring 컨텍스트가 정상 로딩된다")
    void contextLoads() {
        assertThat(true).isTrue();
    }

    @Test
    @DisplayName("C-7: RefreshTokenFamily 가 Flyway schema 와 정합하여 persist 된다")
    void persistRefreshTokenFamilyAndToken() {
        // Given
        final UUID familyId = UUID.randomUUID();
        final UUID userId = UUID.randomUUID();
        final RefreshTokenFamily family = RefreshTokenFamily.create(familyId, userId, null);

        // When
        final RefreshTokenFamily saved = this.familyRepository.saveAndFlush(family);

        // Then
        assertThat(saved.getId()).isEqualTo(familyId);
        assertThat(saved.getUserId()).isEqualTo(userId);
        assertThat(saved.getCreatedAt()).isNotNull();
        assertThat(saved.getUpdatedAt()).isNotNull();
        assertThat(saved.isActive()).isTrue();
    }
}
