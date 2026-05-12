package kr.echoturtle.monolithicapp._support;

import kr.echoturtle.monolithicapp.iot._support.IotMongoTimeSeriesInitializer;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * PostgreSQL과 MongoDB Testcontainer를 클래스 레벨에서 재사용하는 통합 테스트 최상위 베이스.
 *
 * <p>하위 클래스는 컨테이너를 별도로 선언하지 않고 이 클래스를 상속하여
 * PostgreSQL 데이터소스와 MongoDB 접속 프로퍼티를 주입받는다.</p>
 *
 * @since 2026-04-28
 */
@Testcontainers
@ActiveProfiles("test")
public abstract class AbstractPostgresContainerTest {

    protected static final PostgreSQLContainer<?> postgres =
            new PostgreSQLContainer<>("postgres:16-alpine")
                    .withDatabaseName("turtle_test")
                    .withUsername("test")
                    .withPassword("test");

    protected static final MongoDBContainer mongo =
            new MongoDBContainer("mongo:7");

    static {
        postgres.start();
        mongo.start();
        IotMongoTimeSeriesInitializer.ensureCollection(mongo);
    }

    /**
     * Testcontainers가 할당한 PostgreSQL과 MongoDB 접속 정보를 Spring 프로퍼티로 주입한다.
     *
     * @param registry DynamicPropertyRegistry — Spring Test 컨텍스트가 제공한다
     */
    @DynamicPropertySource
    static void overrideDatasource(final DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("spring.data.mongodb.uri", mongo::getReplicaSetUrl);
        registry.add("spring.data.mongodb.database", () -> "test");
    }
}
