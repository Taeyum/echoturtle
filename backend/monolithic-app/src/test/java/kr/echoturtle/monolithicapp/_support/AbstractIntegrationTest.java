package kr.echoturtle.monolithicapp._support;

import org.springframework.boot.test.context.SpringBootTest;

/**
 * Integration 테스트 공통 베이스 클래스.
 *
 * <p>PostgreSQL과 MongoDB Testcontainer 설정은 {@link AbstractPostgresContainerTest} 부모에 위임한다.
 * {@code RANDOM_PORT}로 서버를 구동하여 {@link AbstractRestAssuredIntegrationTest}와
 * Spring ApplicationContext를 공유하고 connection pool 고갈을 방지한다.</p>
 *
 * <p>Redis가 필요한 테스트는 {@link RedisIntegrationSupport}를 함께 사용하거나,
 * 후속 작업에서 Redis 공통 container로 승격한다.</p>
 *
 * @since 2026-04-25
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public abstract class AbstractIntegrationTest extends AbstractPostgresContainerTest {
}
