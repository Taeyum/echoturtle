package kr.echoturtle.monolithicapp._support;

import com.redis.testcontainers.RedisContainer;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.utility.DockerImageName;

/**
 * Redis Testcontainer를 제공하는 통합 테스트 지원 클래스.
 *
 * <p>Redis가 필요한 통합 테스트에서 상속하여 사용한다.
 * {@link AbstractIntegrationTest}와 함께 사용하면 PostgreSQL + Redis 모두 컨테이너로 실행된다.
 * Wave 4a 완료 후 {@link AbstractIntegrationTest}와 통합을 검토할 수 있다.</p>
 *
 * @since 2026-04-28
 */
public abstract class RedisIntegrationSupport extends AbstractIntegrationTest {

    @Container
    protected static final RedisContainer redis =
            new RedisContainer(DockerImageName.parse("redis:7-alpine"))
                    .withReuse(true);

    /**
     * Testcontainers가 할당한 Redis 접속 정보를 Spring 프로퍼티로 주입한다.
     *
     * @param registry DynamicPropertyRegistry — Spring Test 컨텍스트가 제공한다
     */
    @DynamicPropertySource
    static void overrideRedisProperties(final DynamicPropertyRegistry registry) {
        registry.add("spring.data.redis.host", redis::getHost);
        registry.add("spring.data.redis.port", () -> redis.getMappedPort(6379));
        registry.add("spring.data.redis.password", () -> "");
    }
}
