package kr.echoturtle.auth.infrastructure.jwt;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * RS256 알고리즘으로 Access/Refresh JWT 를 발급한다.
 *
 * @since 2026-05-10
 */
@Component
@RequiredArgsConstructor
public class JwtTokenIssuer {

    private final JwtKeyProperties props;
    private final RSASSASigner signer;

    /**
     * Access Token 을 발급한다.
     *
     * @param userId       사용자 ID
     * @param role         사용자 역할
     * @param accountState 계정 상태
     * @param guestId      게스트 연결 ID (nullable)
     * @return 서명된 JWT 문자열
     */
    public String issueAccess(
            final UUID userId,
            final String role,
            final String accountState,
            final UUID guestId
    ) {
        final Instant now = Instant.now();
        final JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer(this.props.issuer())
                .audience(this.props.audience())
                .subject(userId.toString())
                .jwtID(UUID.randomUUID().toString())
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plusSeconds(this.props.accessTtlSeconds())))
                .claim("role", role)
                .claim("accountState", accountState)
                .claim("guestId", guestId == null ? null : guestId.toString())
                .claim("scope", "user")
                .claim("roles", List.of(role))
                .build();
        return sign(claims);
    }

    /**
     * Refresh Token 을 발급하고 발급 결과 record 를 반환한다.
     *
     * @param userId   사용자 ID
     * @param familyId Refresh Token family ID
     * @return 발급된 Refresh Token 정보 ({@link IssuedRefresh})
     */
    public IssuedRefresh issueRefresh(final UUID userId, final UUID familyId) {
        final Instant now = Instant.now();
        final UUID jti = UUID.randomUUID();
        final JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer(this.props.issuer())
                .subject(userId.toString())
                .jwtID(jti.toString())
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plusSeconds(this.props.refreshTtlSeconds())))
                .claim("fid", familyId.toString())
                .claim("type", "refresh")
                .build();
        return new IssuedRefresh(
                sign(claims),
                jti,
                familyId,
                now.plusSeconds(this.props.refreshTtlSeconds())
        );
    }

    private String sign(final JWTClaimsSet claims) {
        try {
            final JWSHeader header = new JWSHeader.Builder(JWSAlgorithm.RS256)
                    .keyID(this.props.kid())
                    .build();
            final SignedJWT jwt = new SignedJWT(header, claims);
            jwt.sign(this.signer);
            return jwt.serialize();
        } catch (final JOSEException e) {
            throw new IllegalStateException("JWT 서명 실패", e);
        }
    }
}
