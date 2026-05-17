package kr.echoturtle.e2e.bootstrap;

import kr.echoturtle.e2e.client.E2EClient;
import kr.echoturtle.e2e.config.E2EConfig;
import kr.echoturtle.e2e.fixture.FixtureLoader;
import kr.echoturtle.e2e.query.NotificationQuery;
import kr.echoturtle.e2e.query.OutboxQuery;
import kr.echoturtle.e2e.trigger.SchedulerTrigger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.net.URISyntaxException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * E2E 인프라 bootstrap smoke 테스트.
 *
 * <p>9개 서비스 외부 기동 없이 plain JUnit 5 로 다음 사항만 검증한다:
 * <ul>
 *   <li>{@link E2EConfig} URL getter 로드 및 파싱</li>
 *   <li>{@link E2EClient} 객체 생성 + RestClient base URL 초기화</li>
 *   <li>{@link FixtureLoader} 객체 생성</li>
 *   <li>{@link OutboxQuery}, {@link NotificationQuery} 생성자 null-guard</li>
 *   <li>{@link SchedulerTrigger} 생성자 + endpoint path 상수 검증</li>
 *   <li>actor 키 상수 4 종 정의 여부</li>
 * </ul>
 * </p>
 *
 * <p>이 테스트는 외부 서비스 연결을 수행하지 않으므로 언제든지 {@code ./gradlew :tests:e2e:test}
 * 로 실행할 수 있다.
 * 실제 E2E 시나리오 테스트는 후속 Issue 에서 {@code @Tag("e2e")} 로 분리한다.</p>
 *
 * @since 2026-05-15
 */
@Tag("e2e-bootstrap")
@DisplayName("E2E 인프라 bootstrap smoke")
class E2EBootstrapContextLoadTest {

    @Test
    @DisplayName("Gateway URL 파싱 — 유효한 URI 형식이어야 한다")
    void gatewayUrl_shouldBeValidUri() throws URISyntaxException {
        final URI uri = new URI(E2EConfig.gatewayBaseUrl());

        assertThat(uri.getScheme()).isIn("http", "https");
        assertThat(uri.getHost()).isNotBlank();
    }

    @Test
    @DisplayName("auth-service URL 파싱 — 유효한 URI 형식이어야 한다")
    void authServiceUrl_shouldBeValidUri() throws URISyntaxException {
        final URI uri = new URI(E2EConfig.authServiceBaseUrl());

        assertThat(uri.getScheme()).isIn("http", "https");
        assertThat(uri.getHost()).isNotBlank();
    }

    @Test
    @DisplayName("E2EClient 생성 — RestClient base URL 초기화가 예외 없이 완료되어야 한다")
    void e2eClient_shouldBeCreatedWithoutException() {
        assertThatCode(() -> new E2EClient(E2EConfig.gatewayBaseUrl(), E2EConfig.authServiceBaseUrl()))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("E2EClient 생성 — null gatewayBaseUrl 이면 NPE 를 던진다")
    void e2eClient_nullGatewayUrl_shouldThrowNpe() {
        assertThatCode(() -> new E2EClient(null, E2EConfig.authServiceBaseUrl()))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    @DisplayName("E2EClient 생성 — null authServiceBaseUrl 이면 NPE 를 던진다")
    void e2eClient_nullAuthServiceUrl_shouldThrowNpe() {
        assertThatCode(() -> new E2EClient(E2EConfig.gatewayBaseUrl(), null))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    @DisplayName("FixtureLoader 생성 — auth-service URL 로 초기화가 예외 없이 완료되어야 한다")
    void fixtureLoader_shouldBeCreatedWithoutException() {
        assertThatCode(() -> new FixtureLoader(E2EConfig.authServiceBaseUrl()))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("FixtureLoader actor 상수 — 5 종이 모두 정의되어야 한다")
    void fixtureLoader_actorConstants_shouldBeDefined() {
        assertThat(FixtureLoader.ACTOR_ADMIN).isEqualTo("admin");
        assertThat(FixtureLoader.ACTOR_PARTICIPANT).isEqualTo("participant");
        assertThat(FixtureLoader.ACTOR_PARTICIPANT2).isEqualTo("participant2");
        assertThat(FixtureLoader.ACTOR_OUTSIDER).isEqualTo("outsider");
        assertThat(FixtureLoader.ACTOR_GUEST).isEqualTo("guest");
    }

    @Test
    @DisplayName("FixtureLoader loginFixture — 알 수 없는 actorKey 이면 IllegalArgumentException 을 던진다")
    void fixtureLoader_unknownActorKey_shouldThrowIllegalArgument() {
        final FixtureLoader loader = new FixtureLoader(E2EConfig.authServiceBaseUrl());

        assertThatCode(() -> loader.loginFixture("unknown-actor"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("unknown-actor");
    }

    @Test
    @DisplayName("SchedulerTrigger 생성 — engagement-service URL 로 초기화가 예외 없이 완료되어야 한다")
    void schedulerTrigger_shouldBeCreatedWithoutException() {
        assertThatCode(() -> new SchedulerTrigger(E2EConfig.engagementServiceBaseUrl()))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("SchedulerTrigger endpoint path — 정의된 경로 상수가 올바른 형식이어야 한다")
    void schedulerTrigger_endpointPath_shouldBeWellFormed() {
        assertThat(SchedulerTrigger.TRIGGER_CANCEL_EXPIRED_PATH)
                .startsWith("/internal/test-fixture/")
                .doesNotContain(" ");
    }

    @Test
    @DisplayName("OutboxQuery 생성 — null jdbcTemplate 이면 NPE 를 던진다")
    void outboxQuery_nullJdbcTemplate_shouldThrowNpe() {
        assertThatCode(() -> new OutboxQuery(null))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    @DisplayName("NotificationQuery 생성 — null jdbcTemplate 이면 NPE 를 던진다")
    void notificationQuery_nullJdbcTemplate_shouldThrowNpe() {
        assertThatCode(() -> new NotificationQuery(null))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    @DisplayName("E2EConfig DB URL — engagement schema JDBC URL 이 올바른 형식이어야 한다")
    void e2eConfig_engagementDbUrl_shouldBeJdbcPostgresql() {
        assertThat(E2EConfig.engagementDbUrl()).startsWith("jdbc:postgresql://");
    }

    @Test
    @DisplayName("E2EConfig DB URL — user_core schema JDBC URL 이 올바른 형식이어야 한다")
    void e2eConfig_userCoreDbUrl_shouldBeJdbcPostgresql() {
        assertThat(E2EConfig.userCoreDbUrl()).startsWith("jdbc:postgresql://");
    }
}
