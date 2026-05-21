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
 * <p>non-local (prod 포함) 프로파일은 local 과 동일하게 전 경로 permitAll 이며,
 * 인증은 {@link kr.echoturtle.gateway.filter.JwtAuthGlobalFilter} 에 위임한다.
 * oauth2ResourceServer JWT 검증은 적용하지 않으므로, Bearer 토큰 없이도
 * Spring Security 레벨에서 401 을 반환하지 않는다.</p>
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
    @DisplayName("prod 프로파일: 전 경로 permitAll — JwtAuthGlobalFilter 인증 위임")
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
         * prod 환경에서 비-allowlist actuator endpoint 가 인증 없이 호출되어도 401 을 반환하지 않음을 검증한다.
         *
         * <p>{@link SecurityConfig#defaultSecurityWebFilterChain} 이 {@code anyExchange().permitAll()} 로
         * 변경되었으므로 Spring Security 레벨에서는 401 을 반환하지 않는다.
         * 인증 판단은 {@link kr.echoturtle.gateway.filter.JwtAuthGlobalFilter} 에 위임된다.</p>
         */
        @Test
        @DisplayName("prod 프로파일에서 /actuator/env 는 인증 없이 401이 아니다 (anyExchange permitAll)")
        void actuatorEnvDoesNotReturn401WithoutAuthInProd() {
            webTestClient.get()
                    .uri("/actuator/env")
                    .exchange()
                    .expectStatus().value(status ->
                            org.assertj.core.api.Assertions.assertThat(status)
                                    .as("anyExchange().permitAll() 이므로 Spring Security 레벨에서 401 이 아니어야 한다")
                                    .isNotEqualTo(HttpStatus.UNAUTHORIZED.value()));
        }

        /**
         * prod 환경에서 일반 API 경로가 인증 없이 호출되어도 Spring Security 레벨에서는 401 을 반환하지 않음을 검증한다.
         *
         * <p>{@link SecurityConfig#defaultSecurityWebFilterChain} 이 {@code anyExchange().permitAll()} 이므로
         * Bearer 토큰 없는 요청도 401 없이 다운스트림(또는 JwtAuthGlobalFilter) 으로 전달된다.
         * FE 가 cookie 기반 인증을 사용하므로 oauth2ResourceServer 는 더 이상 활성화하지 않는다.</p>
         */
        @Test
        @DisplayName("prod 프로파일에서 /api/v1/users/me 는 인증 없이 401이 아니다 (JwtAuthGlobalFilter 위임)")
        void apiEndpointDoesNotReturn401WithoutAuthInProd() {
            webTestClient.get()
                    .uri("/api/v1/users/me")
                    .exchange()
                    .expectStatus().value(status ->
                            org.assertj.core.api.Assertions.assertThat(status)
                                    .as("anyExchange().permitAll() 이므로 Spring Security 레벨에서 401 이 아니어야 한다")
                                    .isNotEqualTo(HttpStatus.UNAUTHORIZED.value()));
        }

        /**
         * prod 환경에서 oauth2ResourceServer 가 SecurityWebFilterChain 에 적용되지 않음을 검증한다.
         *
         * <p>{@link SecurityConfig#defaultSecurityWebFilterChain} 에서 oauth2ResourceServer 설정을 제거했으므로
         * Authorization Bearer 헤더 없이도 Spring Security 가 BearerTokenAuthenticationFilter 를 적용하지 않는다.
         * 임의 경로에 토큰 없는 요청이 401 을 반환하지 않음으로 간접 검증한다.</p>
         */
        @Test
        @DisplayName("prod 프로파일에서 /api/v1/auth/login 은 인증 없이 401이 아니다 (oauth2ResourceServer 미적용 검증)")
        void authLoginDoesNotReturn401WithoutBearerInProd() {
            webTestClient.post()
                    .uri("/api/v1/auth/login")
                    .exchange()
                    .expectStatus().value(status ->
                            org.assertj.core.api.Assertions.assertThat(status)
                                    .as("oauth2ResourceServer 미적용이므로 Spring Security 레벨에서 401 이 아니어야 한다")
                                    .isNotEqualTo(HttpStatus.UNAUTHORIZED.value()));
        }
    }
}
