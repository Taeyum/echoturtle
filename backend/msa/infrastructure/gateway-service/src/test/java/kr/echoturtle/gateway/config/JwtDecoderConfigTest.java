package kr.echoturtle.gateway.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link JwtDecoderConfig} 단위/통합 테스트.
 *
 * <p>G-2 closure 검증: HS256 fallback 제거 후 RS256 {@link NimbusReactiveJwtDecoder}가
 * 단일 빈으로 등록되는지, bean 충돌이 없는지 확인한다.</p>
 */
@DisplayName("JwtDecoderConfig")
class JwtDecoderConfigTest {

    @Nested
    @DisplayName("Happy: RS256 단일 decoder 등록")
    @SpringBootTest(
            webEnvironment = SpringBootTest.WebEnvironment.MOCK,
            properties = {
                    "spring.cloud.compatibility-verifier.enabled=false"
            }
    )
    @TestPropertySource(properties = {
            "eureka.client.enabled=false",
            "jwt.issuer=http://auth-service:8080",
            "jwt.audience=turtle-api",
            "jwt.jwks-uri=http://auth-service:8080/.well-known/jwks.json",
            "gateway.user-service.base-url=http://localhost:8082"
    })
    @ActiveProfiles("local")
    class LocalProfileOnlyJwksTest {

        @Autowired
        private ApplicationContext applicationContext;

        @Test
        @DisplayName("local profile에서 ReactiveJwtDecoder 빈이 정확히 1개 등록된다")
        void shouldRegisterExactlyOneReactiveJwtDecoderBean() {
            // Given & When
            final Map<String, ReactiveJwtDecoder> decoders =
                    this.applicationContext.getBeansOfType(ReactiveJwtDecoder.class);

            // Then: HS256 fallback이 없으므로 1개만 등록되어야 한다
            assertThat(decoders).hasSize(1);
        }

        @Test
        @DisplayName("등록된 ReactiveJwtDecoder는 NimbusReactiveJwtDecoder 타입이다")
        void shouldRegisterNimbusReactiveJwtDecoder() {
            // Given & When
            final ReactiveJwtDecoder decoder =
                    this.applicationContext.getBean(ReactiveJwtDecoder.class);

            // Then
            assertThat(decoder).isInstanceOf(NimbusReactiveJwtDecoder.class);
        }

        @Test
        @DisplayName("local profile에서 LocalHs256JwtDecoderConfig 빈이 존재하지 않는다")
        void shouldNotHaveLocalHs256DecoderBean() {
            // Given & When: LocalHs256JwtDecoderConfig 클래스가 삭제되었으므로 빈도 없어야 한다
            final boolean hasLocalHs256Config =
                    this.applicationContext.getBeanNamesForType(
                            ReactiveJwtDecoder.class
                    ).length > 1;

            // Then
            assertThat(hasLocalHs256Config).isFalse();
        }
    }

    @Nested
    @DisplayName("Happy: prod profile RS256 단일 decoder 등록")
    @SpringBootTest(
            webEnvironment = SpringBootTest.WebEnvironment.MOCK,
            properties = {
                    "spring.cloud.compatibility-verifier.enabled=false"
            }
    )
    @TestPropertySource(properties = {
            "eureka.client.enabled=false",
            "jwt.issuer=http://auth-service:8080",
            "jwt.audience=turtle-api",
            "jwt.jwks-uri=http://auth-service:8080/.well-known/jwks.json",
            "gateway.user-service.base-url=http://user-service:8080"
    })
    @ActiveProfiles("prod")
    class ProdProfileTest {

        @Autowired
        private ApplicationContext applicationContext;

        @Test
        @DisplayName("prod profile에서 ReactiveJwtDecoder 빈이 정확히 1개 등록된다")
        void shouldRegisterExactlyOneReactiveJwtDecoderBeanInProd() {
            // Given & When
            final Map<String, ReactiveJwtDecoder> decoders =
                    this.applicationContext.getBeansOfType(ReactiveJwtDecoder.class);

            // Then
            assertThat(decoders).hasSize(1);
        }

        @Test
        @DisplayName("prod profile에서 등록된 decoder는 NimbusReactiveJwtDecoder 타입이다")
        void shouldRegisterNimbusReactiveJwtDecoderInProd() {
            // Given & When
            final ReactiveJwtDecoder decoder =
                    this.applicationContext.getBean(ReactiveJwtDecoder.class);

            // Then
            assertThat(decoder).isInstanceOf(NimbusReactiveJwtDecoder.class);
        }
    }
}
