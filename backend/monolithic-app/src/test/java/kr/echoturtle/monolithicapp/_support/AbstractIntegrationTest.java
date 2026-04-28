package kr.echoturtle.monolithicapp._support;

import org.springframework.boot.test.context.SpringBootTest;

/**
 * Integration 테스트 공통 베이스 클래스.
 *
 * <p>PostgreSQL Testcontainer 설정은 {@link AbstractPostgresContainerTest} 부모에 위임한다.
 * {@code RANDOM_PORT}로 서버를 구동하여 {@link AbstractRestAssuredIntegrationTest}와
 * Spring ApplicationContext를 공유하고 connection pool 고갈을 방지한다.</p>
 *
 * <p>주의: Redis·MongoDB는 현재 외부 인프라에 위임한다. 해당 컨테이너가 필요한 경우
 * 하위 클래스에서 {@code @Container} 필드를 추가하거나 별도 베이스 클래스를 구성한다.</p>
 *
 * @since 2026-04-25
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public abstract class AbstractIntegrationTest extends AbstractPostgresContainerTest {
}
