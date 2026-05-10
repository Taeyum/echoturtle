package kr.echoturtle.gateway.config;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import reactor.core.publisher.Mono;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * local 프로파일에서 HS256 shared-secret 기반 fallback ReactiveJwtDecoder를 등록한다.
 *
 * <p>auth-service가 미구현된 local 개발 환경에서 {@code jwt.hs256-secret} 프로퍼티를 설정하면
 * JWKS 엔드포인트 없이 HS256 토큰을 검증할 수 있다.
 * prod 환경에서는 이 빈이 절대 활성화되지 않도록 {@code @Profile("local")}로 제한한다.</p>
 *
 * <p>활성화 조건: {@code spring.profiles.active=local} AND {@code jwt.hs256-secret} 프로퍼티 존재.</p>
 *
 * @since 2026-05-10
 */
@Configuration
@Profile("local")
@ConditionalOnProperty(prefix = "jwt", name = "hs256-secret")
public class LocalHs256JwtDecoderConfig {

    /**
     * HS256 shared-secret 기반 ReactiveJwtDecoder를 등록한다.
     *
     * <p>jjwt를 사용하여 토큰을 파싱하고 Spring Security의 {@link Jwt} 객체로 변환한다.
     * subject claim은 JWT standard subject, role/accountState는 custom claim에서 추출한다.</p>
     *
     * @param hs256Secret HS256 서명 시크릿 (최소 32바이트)
     * @return HS256 기반 ReactiveJwtDecoder
     */
    @Bean
    public ReactiveJwtDecoder localHs256JwtDecoder(
            @Value("${jwt.hs256-secret}") final String hs256Secret) {
        final SecretKey secretKey = Keys.hmacShaKeyFor(hs256Secret.getBytes(StandardCharsets.UTF_8));

        return token -> {
            try {
                final Claims claims = Jwts.parser()
                        .verifyWith(secretKey)
                        .build()
                        .parseSignedClaims(token)
                        .getPayload();

                final Instant issuedAt = claims.getIssuedAt() != null
                        ? claims.getIssuedAt().toInstant()
                        : Instant.now();
                final Instant expiresAt = claims.getExpiration() != null
                        ? claims.getExpiration().toInstant()
                        : Instant.now().plusSeconds(3600);

                // subject: userId (monolith 호환 — subject 또는 userId claim 우선순위)
                final String subject = claims.getSubject() != null
                        ? claims.getSubject()
                        : claims.get("userId", String.class);

                return Mono.just(Jwt.withTokenValue(token)
                        .header("alg", "HS256")
                        .subject(subject)
                        .issuedAt(issuedAt)
                        .expiresAt(expiresAt)
                        .claims(c -> {
                            c.put("sub", subject);
                            if (claims.get("role") != null) {
                                c.put("role", claims.get("role", String.class));
                            }
                            if (claims.get("accountState") != null) {
                                c.put("accountState", claims.get("accountState", String.class));
                            }
                            if (claims.get("userId") != null) {
                                c.put("userId", claims.get("userId", String.class));
                            }
                        })
                        .build());
            } catch (io.jsonwebtoken.ExpiredJwtException e) {
                return Mono.error(new JwtException("토큰이 만료되었습니다: " + e.getMessage()));
            } catch (io.jsonwebtoken.JwtException e) {
                return Mono.error(new JwtException("유효하지 않은 토큰입니다: " + e.getMessage()));
            }
        };
    }
}
