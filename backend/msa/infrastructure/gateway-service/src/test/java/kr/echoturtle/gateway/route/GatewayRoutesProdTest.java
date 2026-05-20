package kr.echoturtle.gateway.route;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.cloud.gateway.route.RouteDefinitionLocator;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * prod 프로파일에서 모든 라우트가 K8s Service DNS(http://{service-name}:8080)를 사용하는지 검증한다.
 *
 * <p>Eureka lb:// 대신 K8s 내부 DNS를 사용해야 prod 환경에서 정상 라우팅된다.
 * Spring Cloud 버전 호환성 체크를 비활성화하고 {@link ReactiveJwtDecoder}를 mock으로 제공한다.</p>
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.MOCK,
        properties = {
                "spring.cloud.compatibility-verifier.enabled=false"
        }
)
@ActiveProfiles("prod")
@TestPropertySource(properties = {
        "eureka.client.enabled=false",
        "jwt.issuer=http://auth-service:8080",
        "jwt.audience=turtle-api",
        "jwt.jwks-uri=http://auth-service:8080/.well-known/jwks.json",
        "spring.cloud.compatibility-verifier.enabled=false"
})
@DisplayName("GatewayRoutesProdTest")
class GatewayRoutesProdTest {

    @MockBean
    private ReactiveJwtDecoder reactiveJwtDecoder;

    @Autowired
    private RouteLocator routeLocator;

    @Autowired
    private RouteDefinitionLocator routeDefinitionLocator;

    @Test
    @DisplayName("prod 프로파일의 모든 라우트는 http 스킴을 사용한다")
    void prodRoutesUseHttpScheme() {
        routeLocator.getRoutes().toIterable().forEach(route -> {
            assertThat(route.getUri().getScheme())
                    .as("라우트 %s의 URI 스킴은 http여야 한다", route.getId())
                    .isEqualTo("http");
        });
    }

    @Test
    @DisplayName("prod 프로파일의 모든 라우트는 K8s Service DNS 형식 호스트를 사용한다")
    void prodRoutesUseKubernetesDnsHost() {
        routeLocator.getRoutes().toIterable().forEach(route -> {
            assertThat(route.getUri().getHost())
                    .as("라우트 %s의 호스트는 '-service' 접미사를 가져야 한다", route.getId())
                    .endsWith("-service");
        });
    }

    @Test
    @DisplayName("prod 프로파일의 모든 라우트는 포트 8080을 사용한다")
    void prodRoutesUsePort8080() {
        routeLocator.getRoutes().toIterable().forEach(route -> {
            assertThat(route.getUri().getPort())
                    .as("라우트 %s의 포트는 8080이어야 한다", route.getId())
                    .isEqualTo(8080);
        });
    }

    @Test
    @DisplayName("prod 프로파일에 10개 이상의 서비스 라우트가 등록되어 있다")
    void prodRoutesContainExpectedServiceCount() {
        final long routeCount = routeLocator.getRoutes().count().block();
        // auth, eng-user-alias, user, notif, rdev, rdev-admin, eng, rcoll, chat, home, notif-admin, push-sub = 12개
        assertThat(routeCount).isGreaterThanOrEqualTo(10L);
    }

    /**
     * {@code rdev-admin} route 가 prod 프로파일에 등록되어 있음을 검증한다.
     *
     * <p>robot-device-service 의 {@code POST /api/v1/admin/robots/{id}/commands} 외부 노출을 위해
     * gateway route 에 {@code /api/v1/admin/robots/**} Path predicate 가 필수이다.
     * 미등록 시 외부 호출이 404 로 반환되는 회귀를 차단한다.</p>
     */
    @Test
    @DisplayName("rdev-admin route 가 /api/v1/admin/robots/** Path predicate 로 등록되어 있다")
    void rdevAdminRouteIsRegisteredWithCorrectPathPredicate() {
        final List<String> allPathPredicates = this.routeDefinitionLocator.getRouteDefinitions()
                .filter(routeDef -> "rdev-admin".equals(routeDef.getId()))
                .flatMap(routeDef -> reactor.core.publisher.Flux.fromIterable(routeDef.getPredicates()))
                .filter(pred -> "Path".equals(pred.getName()))
                .map(pred -> pred.getArgs().values())
                .flatMap(values -> reactor.core.publisher.Flux.fromIterable(values))
                .collectList()
                .block();

        assertThat(allPathPredicates)
                .as("rdev-admin route 는 /api/v1/admin/robots/** Path predicate 를 가져야 한다")
                .isNotNull()
                .isNotEmpty()
                .anyMatch(path -> path.contains("/api/v1/admin/robots/"));
    }

    /**
     * {@code notif-admin} route 가 prod 프로파일에 등록되어 있음을 검증한다.
     *
     * <p>notification-service 의 {@code /api/v1/admin/notifications/**} 외부 노출을 위해
     * gateway route 에 해당 Path predicate 가 필수이다.</p>
     */
    @Test
    @DisplayName("notif-admin route 가 /api/v1/admin/notifications/** Path predicate 로 등록되어 있다")
    void notifAdminRouteIsRegisteredWithCorrectPathPredicate() {
        final List<String> allPathPredicates = this.routeDefinitionLocator.getRouteDefinitions()
                .filter(routeDef -> "notif-admin".equals(routeDef.getId()))
                .flatMap(routeDef -> reactor.core.publisher.Flux.fromIterable(routeDef.getPredicates()))
                .filter(pred -> "Path".equals(pred.getName()))
                .map(pred -> pred.getArgs().values())
                .flatMap(values -> reactor.core.publisher.Flux.fromIterable(values))
                .collectList()
                .block();

        assertThat(allPathPredicates)
                .as("notif-admin route 는 /api/v1/admin/notifications/** Path predicate 를 가져야 한다")
                .isNotNull()
                .isNotEmpty()
                .anyMatch(path -> path.contains("/api/v1/admin/notifications/"));
    }

    /**
     * {@code push-sub} route 가 prod 프로파일에 등록되어 있음을 검증한다.
     *
     * <p>notification-service 의 {@code /api/v1/push-subscriptions/**} 외부 노출을 위해
     * gateway route 에 해당 Path predicate 가 필수이다.</p>
     */
    @Test
    @DisplayName("push-sub route 가 /api/v1/push-subscriptions/** Path predicate 로 등록되어 있다")
    void pushSubRouteIsRegisteredWithCorrectPathPredicate() {
        final List<String> allPathPredicates = this.routeDefinitionLocator.getRouteDefinitions()
                .filter(routeDef -> "push-sub".equals(routeDef.getId()))
                .flatMap(routeDef -> reactor.core.publisher.Flux.fromIterable(routeDef.getPredicates()))
                .filter(pred -> "Path".equals(pred.getName()))
                .map(pred -> pred.getArgs().values())
                .flatMap(values -> reactor.core.publisher.Flux.fromIterable(values))
                .collectList()
                .block();

        assertThat(allPathPredicates)
                .as("push-sub route 는 /api/v1/push-subscriptions/** Path predicate 를 가져야 한다")
                .isNotNull()
                .isNotEmpty()
                .anyMatch(path -> path.contains("/api/v1/push-subscriptions/"));
    }

    /**
     * {@code eng} route 가 {@code /api/v1/sse/**} Path predicate 를 포함하여 등록되어 있음을 검증한다.
     *
     * <p>engagement-service 의 SSE ticket endpoint {@code POST /api/v1/sse/tickets} 외부 노출을 위해
     * gateway eng route 에 {@code /api/v1/sse/**} Path predicate 가 필수이다.</p>
     */
    @Test
    @DisplayName("eng route 가 /api/v1/sse/** Path predicate 를 포함한다")
    void engRouteContainsSsePath() {
        final List<String> allPathPredicates = this.routeDefinitionLocator.getRouteDefinitions()
                .filter(routeDef -> "eng".equals(routeDef.getId()))
                .flatMap(routeDef -> reactor.core.publisher.Flux.fromIterable(routeDef.getPredicates()))
                .filter(pred -> "Path".equals(pred.getName()))
                .map(pred -> pred.getArgs().values())
                .flatMap(values -> reactor.core.publisher.Flux.fromIterable(values))
                .collectList()
                .block();

        assertThat(allPathPredicates)
                .as("eng route 는 /api/v1/sse/** Path predicate 를 가져야 한다")
                .isNotNull()
                .isNotEmpty()
                .anyMatch(path -> path.contains("/api/v1/sse/"));
    }

    /**
     * {@code eng} route 가 {@code /api/v1/rankings/**} Path predicate 를 포함하여 등록되어 있음을 검증한다.
     *
     * <p>engagement-service 의 누적 랭킹 endpoint {@code GET /api/v1/rankings/cumulative} 외부 노출을 위해
     * gateway eng route 에 {@code /api/v1/rankings/**} Path predicate 가 필수이다.</p>
     */
    @Test
    @DisplayName("eng route 가 /api/v1/rankings/** Path predicate 를 포함한다")
    void engRouteContainsRankingsPath() {
        final List<String> allPathPredicates = this.routeDefinitionLocator.getRouteDefinitions()
                .filter(routeDef -> "eng".equals(routeDef.getId()))
                .flatMap(routeDef -> reactor.core.publisher.Flux.fromIterable(routeDef.getPredicates()))
                .filter(pred -> "Path".equals(pred.getName()))
                .map(pred -> pred.getArgs().values())
                .flatMap(values -> reactor.core.publisher.Flux.fromIterable(values))
                .collectList()
                .block();

        assertThat(allPathPredicates)
                .as("eng route 는 /api/v1/rankings/** Path predicate 를 가져야 한다")
                .isNotNull()
                .isNotEmpty()
                .anyMatch(path -> path.contains("/api/v1/rankings/"));
    }

    /**
     * {@code eng} route 가 {@code /api/v1/share/**} Path predicate 를 포함하여 등록되어 있음을 검증한다.
     *
     * <p>engagement-service 의 Kakao 지도 이미지 프록시 endpoint {@code GET /api/v1/share/map-image} 외부 노출을 위해
     * gateway eng route 에 {@code /api/v1/share/**} Path predicate 가 필수이다.</p>
     */
    @Test
    @DisplayName("eng route 가 /api/v1/share/** Path predicate 를 포함한다")
    void engRouteContainsSharePath() {
        final List<String> allPathPredicates = this.routeDefinitionLocator.getRouteDefinitions()
                .filter(routeDef -> "eng".equals(routeDef.getId()))
                .flatMap(routeDef -> reactor.core.publisher.Flux.fromIterable(routeDef.getPredicates()))
                .filter(pred -> "Path".equals(pred.getName()))
                .map(pred -> pred.getArgs().values())
                .flatMap(values -> reactor.core.publisher.Flux.fromIterable(values))
                .collectList()
                .block();

        assertThat(allPathPredicates)
                .as("eng route 는 /api/v1/share/** Path predicate 를 가져야 한다")
                .isNotNull()
                .isNotEmpty()
                .anyMatch(path -> path.contains("/api/v1/share/"));
    }

    /**
     * {@code rdev-admin} route 가 {@code /api/v1/iot/robots/**} Path predicate 를 포함하여 등록되어 있음을 검증한다.
     *
     * <p>robot-device-service 의 IoT alias endpoint {@code POST /api/v1/iot/robots/{id}/commands} 및
     * {@code POST /api/v1/iot/robots/{id}/manual-control} 외부 노출을 위해
     * gateway rdev-admin route 에 {@code /api/v1/iot/robots/**} Path predicate 가 필수이다.</p>
     */
    @Test
    @DisplayName("rdev-admin route 가 /api/v1/iot/robots/** Path predicate 를 포함한다")
    void rdevAdminRouteContainsIotRobotsPath() {
        final List<String> allPathPredicates = this.routeDefinitionLocator.getRouteDefinitions()
                .filter(routeDef -> "rdev-admin".equals(routeDef.getId()))
                .flatMap(routeDef -> reactor.core.publisher.Flux.fromIterable(routeDef.getPredicates()))
                .filter(pred -> "Path".equals(pred.getName()))
                .map(pred -> pred.getArgs().values())
                .flatMap(values -> reactor.core.publisher.Flux.fromIterable(values))
                .collectList()
                .block();

        assertThat(allPathPredicates)
                .as("rdev-admin route 는 /api/v1/iot/robots/** Path predicate 를 가져야 한다")
                .isNotNull()
                .isNotEmpty()
                .anyMatch(path -> path.contains("/api/v1/iot/robots/"));
    }

    /**
     * {@code chat} route 가 {@code /api/v1/iot/media/**} Path predicate 를 포함하여 등록되어 있음을 검증한다.
     *
     * <p>chat-media-service 의 IoT 미디어 presigned URL 발급 및 binary 조회 endpoint 외부 노출을 위해
     * gateway chat route 에 {@code /api/v1/iot/media/**} Path predicate 가 필수이다.</p>
     */
    @Test
    @DisplayName("chat route 가 /api/v1/iot/media/** Path predicate 를 포함한다")
    void chatRouteContainsIotMediaPath() {
        final List<String> allPathPredicates = this.routeDefinitionLocator.getRouteDefinitions()
                .filter(routeDef -> "chat".equals(routeDef.getId()))
                .flatMap(routeDef -> reactor.core.publisher.Flux.fromIterable(routeDef.getPredicates()))
                .filter(pred -> "Path".equals(pred.getName()))
                .map(pred -> pred.getArgs().values())
                .flatMap(values -> reactor.core.publisher.Flux.fromIterable(values))
                .collectList()
                .block();

        assertThat(allPathPredicates)
                .as("chat route 는 /api/v1/iot/media/** Path predicate 를 가져야 한다")
                .isNotNull()
                .isNotEmpty()
                .anyMatch(path -> path.contains("/api/v1/iot/media/"));
    }

    /**
     * Gateway 외부 라우팅에 /internal/** Path predicate 가 미등록임을 검증한다.
     *
     * <p>user-service {@code /internal/users/**} 는 서비스 간 내부 전용 API 이므로
     * Gateway의 allowlist route 에 등록하지 않는다. 이 테스트는 /internal 을 매칭하는
     * Path predicate 가 Gateway route 정의에 없음을 명시적으로 검증하여 회귀를 차단한다.</p>
     */
    @Test
    @DisplayName("Gateway route 에 /internal/** Path predicate 가 미등록 — 외부 노출 차단 검증")
    void noInternalPathRegisteredInGatewayRoutes() {
        final List<String> allPathPredicates = this.routeDefinitionLocator.getRouteDefinitions()
                .flatMap(routeDef -> reactor.core.publisher.Flux.fromIterable(routeDef.getPredicates()))
                .filter(pred -> "Path".equals(pred.getName()))
                .map(pred -> pred.getArgs().values())
                .flatMap(values -> reactor.core.publisher.Flux.fromIterable(values))
                .collectList()
                .block();

        assertThat(allPathPredicates)
                .as("Gateway route 에 /internal/** Path predicate 는 등록되지 않아야 한다")
                .isNotNull()
                .noneMatch(path -> path.startsWith("/internal"));
    }
}
