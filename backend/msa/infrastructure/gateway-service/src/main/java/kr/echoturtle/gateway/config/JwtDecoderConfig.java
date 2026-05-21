package kr.echoturtle.gateway.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;

import java.util.List;

/**
 * RS256/JWKS 기반 ReactiveJwtDecoder 빈을 등록한다.
 *
 * <p>auth-service JWKS endpoint가 JWT 검증의 유일한 SoT(Source of Truth)이다.
 * HS256 로컬 fallback은 auth-service JWKS와 contract drift를 유발하므로 제거한다.
 * issuer와 audience를 함께 검증하여 토큰 위조 및 잘못된 발급자 수용을 방지한다.</p>
 *
 * @since 2026-05-10
 */
@Configuration
public class JwtDecoderConfig {

    /**
     * RS256/JWKS 기반 ReactiveJwtDecoder를 등록한다.
     *
     * <p>issuer 검증과 audience 검증을 모두 적용한다.
     * auth-service가 발급한 JWT만 수용하며, 다른 issuer 또는 audience의 토큰은 검증 실패 처리한다.</p>
     *
     * @param jwksUri  JWKS 엔드포인트 URI (예: http://auth-service:8080/.well-known/jwks.json)
     * @param issuer   JWT 발급자 URI (예: http://auth-service:8080)
     * @param audience JWT 수신자 식별자 (예: turtle-api)
     * @return issuer/audience 검증이 포함된 NimbusReactiveJwtDecoder
     */
    @Bean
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
