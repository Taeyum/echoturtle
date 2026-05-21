package kr.echoturtle.monolithicapp.auth.infrastructure.jwt;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * application.yml {@code app.security.jwt.*} 프로퍼티를 바인딩하는 설정 record.
 *
 * <p>PEM 키가 미설정(blank)인 경우 {@link JwtKeyConfig}가 dev용 ephemeral RSA 키를 자동 생성한다.</p>
 *
 * @param issuer            JWT iss 클레임 값 (필수)
 * @param kid               JWK key ID (필수)
 * @param privateKeyPem     PKCS#8 PEM 인코딩 RSA 개인키 (선택 — dev 자동생성 시 null/blank 허용)
 * @param publicKeyPem      X.509 PEM 인코딩 RSA 공개키 (선택)
 * @param accessTtlSeconds  Access Token TTL (초, 기본 3600)
 * @param refreshTtlSeconds Refresh Token TTL (초, 기본 1209600)
 * @since 2026-04-23
 */
@Validated
@ConfigurationProperties(prefix = "app.security.jwt")
public record JwtKeyProperties(
        @NotBlank String issuer,
        @NotBlank String kid,
        String privateKeyPem,
        String publicKeyPem,
        @Positive long accessTtlSeconds,
        @Positive long refreshTtlSeconds
) {}
