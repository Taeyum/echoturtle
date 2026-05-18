package kr.echoturtle.gateway.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

/**
 * Gateway SecurityWebFilterChain 의 actuator 접근 정책을 프로파일별로 검증한다.
 *
 * <p>local 프로파일은 {@code /actuator/health}, {@code /actuator/info} 를 permitAll 로 허용하고
 * 나머지 경로도 permitAll (인증은 JwtAuthGlobalFilter 위임) 한다.</p>
 *
 * <p>non-local (prod 포함) 프로파일은 k8s liveness/readiness/startup probe 호출을 위해
 * {@code /actuator/health/**}, {@code /actuator/info} 를 permitAll 로 허용하고 나머지 경로는
 * oauth2ResourceServer JWT 검증으로 인증을 요구한다.</p>
 *
 * @since 2026-05-14
 */
@DisplayName("LocalActuatorPublicTest")
class LocalActuatorPublicTest {

    @Nested
    @DisplayName("local 프로파일: actuator 공개 접근")
    @SpringBootTest(
            webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
            properties = {
                    "spring.cloud.compatibility-verifier.enabled=false"
            }
    )
    @ActiveProfiles("local")
    @TestPropertySource(properties = {
            "eureka.client.enabled=false",
            "jwt.issuer=http://auth-service:8080",
            "jwt.audience=turtle-api",
            "jwt.jwks-uri=http://auth-service:8080/.well-known/jwks.json",
            "gateway.user-service.base-url=http://localhost:8082"
    })
    class LocalProfileActuatorTest {

        @MockBean
        private ReactiveJwtDecoder reactiveJwtDecoder;

        @Autowired
        private WebTestClient webTestClient;

        @Test
        @DisplayName("/actuator/health 는 인증 없이 200을 반환한다")
        void actuatorHealthReturns200WithoutAuth() {
            webTestClient.get()
                    .uri("/actuator/health")
                    .exchange()
                    .expectStatus().isOk();
        }

        @Test
        @DisplayName("/actuator/info 는 인증 없이 200을 반환한다")
        void actuatorInfoReturns200WithoutAuth() {
            webTestClient.get()
                    .uri("/actuator/info")
                    .exchange()
                    .expectStatus().isOk();
        }
    }

    @Nested
    @DisplayName("prod 프로파일: actuator health probe 공개 + 비-allowlist 경로 인증 요구")
    @SpringBootTest(
            webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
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
            "gateway.user-service.base-url=http://user-service:8080"
    })
    class ProdProfileActuatorTest {

        @MockBean
        private ReactiveJwtDecoder reactiveJwtDecoder;

        @Autowired
        private WebTestClient webTestClient;

        /**
         * prod 환경에서 {@code /actuator/health} 가 인증 없이 200을 반환함을 검증한다.
         *
         * <p>k8s liveness/readiness/startup probe 가 Bearer 토큰 없이 호출하므로 permitAll 이 정합한
         * 의도이다. {@link SecurityConfig#defaultSecurityWebFilterChain} 의 permitAll 매처 회귀를 차단한다.</p>
         */
        @Test
        @DisplayName("prod 프로파일에서 /actuator/health 는 인증 없이 200을 반환한다 (k8s probe 의도)")
        void actuatorHealthReturns200WithoutAuthInProd() {
            webTestClient.get()
                    .uri("/actuator/health")
                    .exchange()
                    .expectStatus().isOk();
        }

        /**
         * prod 환경에서 {@code /actuator/health/liveness} 같은 sub-path 도 인증 없이 접근 가능함을 검증한다.
         *
         * <p>SecurityConfig 의 permitAll 매처가 {@code /actuator/health/**} 패턴이므로 sub-path 도
         * Spring Security 레벨에서 401 을 반환하지 않아야 한다. 실제 health probe endpoint 가
         * Spring Boot 자동 활성화 대상이 아닐 수 있으므로 (404 가능) 401 만 회귀 차단 대상으로 한다.</p>
         */
        @Test
        @DisplayName("prod 프로파일에서 /actuator/health/liveness 는 인증 없이 401이 아니다 (permitAll /** 매처 보호)")
        void actuatorHealthSubPathDoesNotReturn401InProd() {
            webTestClient.get()
                    .uri("/actuator/health/liveness")
                    .exchange()
                    .expectStatus().value(status ->
                            org.assertj.core.api.Assertions.assertThat(status)
                                    .as("permitAll 매처가 /actuator/health/** 패턴이므로 sub-path 가 401 이면 안 된다")
                                    .isNotEqualTo(HttpStatus.UNAUTHORIZED.value()));
        }

        /**
         * prod 환경에서 비-allowlist actuator endpoint 가 인증 없이 호출되면 401 을 반환함을 검증한다.
         *
         * <p>{@code /actuator/health/**}, {@code /actuator/info} 외의 actuator 경로는 prod 에서
         * 노출되지 않더라도 Spring Security WebFilterChain 이 authorizeExchange 평가를 먼저 수행하여
         * 401 을 반환한다. 추후 actuator endpoint 가 실수로 permitAll 매처에 추가되는 회귀를 차단한다.</p>
         */
        @Test
        @DisplayName("prod 프로파일에서 /actuator/env 는 인증 없이 401을 반환한다 (비-allowlist actuator 보호)")
        void actuatorEnvReturns401WithoutAuthInProd() {
            webTestClient.get()
                    .uri("/actuator/env")
                    .exchange()
                    .expectStatus().isEqualTo(HttpStatus.UNAUTHORIZED);
        }

        /**
         * prod 환경에서 비-actuator 일반 API 경로가 인증 없이 호출되면 401 을 반환함을 검증한다.
         *
         * <p>{@code anyExchange().authenticated()} 동작 회귀 보호. permitAll 매처가 의도치 않게
         * 전체 경로로 확장되는 회귀를 차단한다.</p>
         */
        @Test
        @DisplayName("prod 프로파일에서 /api/v1/users/me 는 인증 없이 401을 반환한다 (anyExchange 보호)")
        void apiEndpointReturns401WithoutAuthInProd() {
            webTestClient.get()
                    .uri("/api/v1/users/me")
                    .exchange()
                    .expectStatus().isEqualTo(HttpStatus.UNAUTHORIZED);
        }
    }
}
