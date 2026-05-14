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
 * local 프로파일에서 actuator health/info 엔드포인트가 인증 없이 200을 반환하는지 검증한다.
 *
 * <p>{@link SecurityConfig#localSecurityWebFilterChain} 의 permitAll 설정이
 * {@code /actuator/health}, {@code /actuator/info} 에 적용되었는지 회귀 보호한다.</p>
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
    @DisplayName("prod 프로파일: actuator 인증 요구")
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

        @Test
        @DisplayName("prod 프로파일에서 /actuator/health 는 인증 없이 401을 반환한다")
        void actuatorHealthReturns401WithoutAuthInProd() {
            webTestClient.get()
                    .uri("/actuator/health")
                    .exchange()
                    .expectStatus().isEqualTo(HttpStatus.UNAUTHORIZED);
        }
    }
}
