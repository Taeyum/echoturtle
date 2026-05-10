package kr.echoturtle.gateway.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;

import java.util.List;

/**
 * ReactiveJwtDecoder 빈을 프로파일에 따라 등록한다.
 *
 * <p>기본(prod/default)은 RS256 + JWKS endpoint 기반 디코더를 사용하고,
 * local 프로파일에서 {@code jwt.hs256-secret} 프로퍼티가 있을 때만
 * {@link LocalHs256JwtDecoderConfig}의 HS256 fallback 디코더가 활성화된다.</p>
 *
 * @since 2026-05-10
 */
@Configuration
public class JwtDecoderConfig {

    /**
     * RS256/JWKS 기반 ReactiveJwtDecoder를 등록한다.
     *
     * <p>issuer 검증과 audience 검증을 함께 적용한다.
     * {@code jwt.hs256-secret} 프로퍼티가 없을 때만 활성화되어
     * local HS256 fallback과 충돌하지 않는다.</p>
     *
     * @param jwksUri  JWKS 엔드포인트 URI (예: http://auth-service:8080/.well-known/jwks.json)
     * @param issuer   JWT 발급자 URI (예: http://auth-service:8080)
     * @param audience JWT 수신자 식별자 (예: turtle-api)
     * @return issuer/audience 검증이 포함된 NimbusReactiveJwtDecoder
     */
    @Bean
    @ConditionalOnProperty(prefix = "jwt", name = "hs256-secret", matchIfMissing = true)
    public ReactiveJwtDecoder reactiveJwtDecoder(
            @Value("${jwt.jwks-uri}") final String jwksUri,
            @Value("${jwt.issuer}") final String issuer,
            @Value("${jwt.audience}") final String audience) {
        final NimbusReactiveJwtDecoder decoder = NimbusReactiveJwtDecoder
                .withJwkSetUri(jwksUri)
                .build();

        final OAuth2TokenValidator<Jwt> issuerValidator = JwtValidators.createDefaultWithIssuer(issuer);
        final OAuth2TokenValidator<Jwt> audienceValidator = new JwtClaimValidator<List<String>>(
                "aud",
                aud -> aud != null && aud.contains(audience)
        );
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(issuerValidator, audienceValidator));
        return decoder;
    }
}
