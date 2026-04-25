package kr.echoturtle.monolithicapp._support;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Integration 테스트 공통 베이스 클래스.
 *
 * <p>Testcontainers 로 PostgreSQL 컨테이너를 클래스 레벨에서 재사용하고,
 * {@link DynamicPropertySource}로 {@code spring.datasource.*} 프로퍼티를 동적으로 주입한다.</p>
 *
 * <p>하위 클래스는 별도 {@code @SpringBootTest} 없이 이 클래스를 상속만 하면
 * Testcontainers + {@code test} 프로파일 기반의 전체 ApplicationContext 로딩이 적용된다.</p>
 *
 * <p>주의: Redis / MongoDB 는 현재 외부 인프라에 위임한다. 해당 컨테이너가 필요한 경우
 * 하위 클래스에서 {@code @Container} 필드를 추가하거나 별도 베이스 클래스를 구성한다.</p>
 *
 * @since 2026-04-25
 */
@SpringBootTest
@Testcontainers
@ActiveProfiles("test")
public abstract class AbstractIntegrationTest {

    @Container
    protected static final PostgreSQLContainer<?> postgres =
            new PostgreSQLContainer<>("postgres:16-alpine")
                    .withDatabaseName("turtle_test")
                    .withUsername("test")
                    .withPassword("test")
                    .withReuse(true);

    /**
     * Testcontainers 가 할당한 PostgreSQL 접속 정보를 Spring 프로퍼티로 주입한다.
     *
     * @param registry DynamicPropertyRegistry — Spring Test 컨텍스트가 제공한다
     */
    @DynamicPropertySource
    static void overrideDatasource(final DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.flyway.enabled", () -> "true");
    }
}
