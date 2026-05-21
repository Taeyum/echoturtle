package kr.echoturtle.chatmedia.infrastructure.security;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.MessagingException;
import org.springframework.stereotype.Component;

import java.text.ParseException;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * STOMP CONNECT 프레임의 Access Token 을 RS256 으로 검증하는 컴포넌트.
 *
 * <p>검증 단계:
 * <ol>
 *   <li>토큰 파싱 — 형식 오류 즉시 거부</li>
 *   <li>kid 헤더 확인 — JWKS 에 등록된 키 조회</li>
 *   <li>RS256 서명 검증</li>
 *   <li>exp 만료 검증</li>
 *   <li>issuer 검증</li>
 *   <li>audience 검증</li>
 * </ol>
 * </p>
 *
 * <p>검증 실패 시 단계별 명시적 {@link MessagingException} 을 throw 한다.</p>
 *
 * @since 2026-05-19
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class JwtTokenValidator {

    private final JwksClient jwksClient;
    private final JwksProperties properties;

    /**
     * Access Token 을 검증하고 {@link JwtClaims} 를 반환한다.
     *
     * <p>서명, 만료, issuer, audience 를 순서대로 검증한다.
     * 어느 단계에서든 실패 시 {@link MessagingException} 을 throw 하여 STOMP CONNECT 를 거부한다.</p>
     *
     * @param token Bearer JWT 문자열 (Bearer 접두사 제거 후)
     * @return 검증된 {@link JwtClaims}
     * @throws MessagingException 토큰 파싱 실패 / kid 불일치 / 서명 오류 / 만료 / issuer 불일치 / audience 불일치 시
     */
    public JwtClaims validateAccess(final String token) {
        Objects.requireNonNull(token, "token 은 null 일 수 없습니다");

        final SignedJWT jwt = parseToken(token);
        final String kid = extractKid(jwt);
        final RSASSAVerifier verifier = resolveVerifier(kid);

        verifySignature(jwt, verifier);

        final JWTClaimsSet claims = extractClaims(jwt);
        verifyNotExpired(claims);
        verifyIssuer(claims);
        verifyAudience(claims);

        return buildJwtClaims(jwt, claims, kid);
    }

    private SignedJWT parseToken(final String token) {
        try {
            return SignedJWT.parse(token);
        } catch (final ParseException e) {
            log.debug("JWT 파싱 실패: {}", e.getMessage());
            throw new MessagingException("JWT 토큰 파싱 실패");
        }
    }

    private String extractKid(final SignedJWT jwt) {
        final String kid = jwt.getHeader().getKeyID();
        if (kid == null || kid.isBlank()) {
            throw new MessagingException("JWT kid 헤더가 없습니다");
        }
        return kid;
    }

    private RSASSAVerifier resolveVerifier(final String kid) {
        final Map<String, RSASSAVerifier> verifiers = this.jwksClient.verifiers();
        final RSASSAVerifier verifier = verifiers.get(kid);
        if (verifier == null) {
            throw new MessagingException("알 수 없는 kid: " + kid);
        }
        return verifier;
    }

    private void verifySignature(final SignedJWT jwt, final RSASSAVerifier verifier) {
        try {
            if (!jwt.verify(verifier)) {
                throw new MessagingException("JWT RS256 서명 검증 실패");
            }
        } catch (final JOSEException e) {
            log.debug("JWT 서명 검증 예외: {}", e.getMessage());
            throw new MessagingException("JWT 서명 검증 오류: " + e.getMessage());
        }
    }

    private JWTClaimsSet extractClaims(final SignedJWT jwt) {
        try {
            return jwt.getJWTClaimsSet();
        } catch (final ParseException e) {
            throw new MessagingException("JWT 클레임 추출 실패");
        }
    }

    private void verifyNotExpired(final JWTClaimsSet claims) {
        if (claims.getExpirationTime() == null
                || claims.getExpirationTime().toInstant().isBefore(Instant.now())) {
            throw new MessagingException("JWT 가 만료되었습니다");
        }
    }

    private void verifyIssuer(final JWTClaimsSet claims) {
        if (!this.properties.issuer().equals(claims.getIssuer())) {
            throw new MessagingException("JWT issuer 불일치: expected=" + this.properties.issuer()
                    + ", actual=" + claims.getIssuer());
        }
    }

    private void verifyAudience(final JWTClaimsSet claims) {
        final java.util.List<String> audience = claims.getAudience();
        if (audience == null || !audience.contains(this.properties.audience())) {
            throw new MessagingException("JWT audience 불일치: expected=" + this.properties.audience()
                    + ", actual=" + audience);
        }
    }

    private JwtClaims buildJwtClaims(
            final SignedJWT jwt,
            final JWTClaimsSet claims,
            final String kid
    ) {
        return new JwtClaims(
                UUID.fromString(claims.getSubject()),
                UUID.fromString(claims.getJWTID()),
                claims.getIssueTime().toInstant(),
                claims.getExpirationTime().toInstant(),
                (String) claims.getClaim("role"),
                (String) claims.getClaim("accountState"),
                claims.getClaim("guestId") == null
                        ? null
                        : UUID.fromString((String) claims.getClaim("guestId")),
                kid
        );
    }
}
