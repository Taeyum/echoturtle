package kr.echoturtle.auth.infrastructure.jwt;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * {@code app.security.jwt.*} 프로퍼티를 바인딩하는 설정 record.
 *
 * <p>PEM 키가 미설정(blank) 인 경우 {@link JwtKeyConfig} 가 dev 용 ephemeral RSA 키를 자동 생성한다.</p>
 *
 * <p>{@code issuer} 와 {@code audience} 기본값은 Gateway {@code JwtDecoderConfig} 와 동일해야 한다.</p>
 *
 * @param issuer            JWT iss 클레임 값 (필수) — Gateway 기본값 {@code http://auth-service:8080}
 * @param audience          JWT aud 클레임 값 (필수) — Gateway 기본값 {@code turtle-api}
 * @param kid               JWK key ID (필수)
 * @param privateKeyPem     PKCS#8 PEM 인코딩 RSA 개인키 (선택 — dev 자동생성 시 null/blank 허용)
 * @param publicKeyPem      X.509 PEM 인코딩 RSA 공개키 (선택)
 * @param accessTtlSeconds  Access Token TTL (초)
 * @param refreshTtlSeconds Refresh Token TTL (초)
 * @since 2026-05-10
 */
@Validated
@ConfigurationProperties(prefix = "app.security.jwt")
public record JwtKeyProperties(
        @NotBlank String issuer,
        @NotBlank String audience,
        @NotBlank String kid,
        String privateKeyPem,
        String publicKeyPem,
        @Positive long accessTtlSeconds,
        @Positive long refreshTtlSeconds
) {}
