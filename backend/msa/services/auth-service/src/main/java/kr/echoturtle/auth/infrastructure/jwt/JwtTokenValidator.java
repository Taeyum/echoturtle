package kr.echoturtle.auth.infrastructure.jwt;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.text.ParseException;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import kr.echoturtle.auth.domain.AuthErrorCode;
import kr.echoturtle.common.web.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * RS256 JWT 서명/만료/issuer 검증기.
 *
 * <p>토큰 헤더의 {@code kid} 로 {@link RSASSAVerifier} 를 선택하여 검증한다.
 * JWKS 엔드포인트에 등록된 모든 키를 검증에 사용하므로 key rotation overlap window 를 지원한다.</p>
 *
 * @since 2026-05-10
 */
@Component
@RequiredArgsConstructor
public class JwtTokenValidator {

    private final Map<String, RSASSAVerifier> verifiers;
    private final JwtKeyProperties props;

    /**
     * Access Token 을 검증하고 클레임을 반환한다.
     *
     * @param token Bearer JWT 문자열
     * @return 검증된 {@link JwtClaims}
     * @throws BusinessException 서명/만료/issuer 오류 시 (AUTH_010, AUTH_012, AUTH_013)
     */
    public JwtClaims validateAccess(final String token) {
        final SignedJWT jwt = parseAndVerify(token, false);
        try {
            final JWTClaimsSet claims = jwt.getJWTClaimsSet();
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
                    jwt.getHeader().getKeyID()
            );
        } catch (final ParseException e) {
            throw new BusinessException(AuthErrorCode.TOKEN_PARSE_FAILED, "Token 클레임 추출 실패");
        }
    }

    /**
     * Refresh Token 을 검증하고 클레임을 반환한다.
     *
     * @param token Refresh JWT 문자열
     * @return 검증된 {@link RefreshClaims}
     * @throws BusinessException 서명/만료/형식 오류 시 (AUTH_006, AUTH_007, AUTH_008)
     */
    public RefreshClaims validateRefresh(final String token) {
        final SignedJWT jwt = parseAndVerify(token, true);
        try {
            final JWTClaimsSet claims = jwt.getJWTClaimsSet();
            if (!"refresh".equals(claims.getClaim("type"))) {
                throw new BusinessException(AuthErrorCode.REFRESH_TOKEN_FORMAT);
            }
            return new RefreshClaims(
                    UUID.fromString(claims.getSubject()),
                    UUID.fromString(claims.getJWTID()),
                    UUID.fromString((String) claims.getClaim("fid")),
                    claims.getIssueTime().toInstant(),
                    claims.getExpirationTime().toInstant()
            );
        } catch (final ParseException e) {
            throw new BusinessException(AuthErrorCode.TOKEN_PARSE_FAILED, "Token 클레임 추출 실패");
        }
    }

    private SignedJWT parseAndVerify(final String token, final boolean isRefresh) {
        try {
            final SignedJWT jwt = SignedJWT.parse(token);
            final String kid = jwt.getHeader().getKeyID();
            if (kid == null || kid.isBlank()) {
                throw new BusinessException(
                        isRefresh ? AuthErrorCode.REFRESH_TOKEN_SIGNATURE : AuthErrorCode.ACCESS_TOKEN_SIGNATURE,
                        "kid 헤더 누락"
                );
            }
            final RSASSAVerifier verifier = this.verifiers.get(kid);
            if (verifier == null) {
                throw new BusinessException(
                        isRefresh ? AuthErrorCode.REFRESH_TOKEN_SIGNATURE : AuthErrorCode.ACCESS_TOKEN_SIGNATURE,
                        "알 수 없는 kid: " + kid
                );
            }
            if (!jwt.verify(verifier)) {
                throw new BusinessException(
                        isRefresh ? AuthErrorCode.REFRESH_TOKEN_SIGNATURE : AuthErrorCode.ACCESS_TOKEN_SIGNATURE
                );
            }
            final JWTClaimsSet claims = jwt.getJWTClaimsSet();
            if (!this.props.issuer().equals(claims.getIssuer())) {
                throw new BusinessException(AuthErrorCode.TOKEN_INVALID, "Issuer 불일치");
            }
            if (claims.getExpirationTime() == null
                    || claims.getExpirationTime().toInstant().isBefore(Instant.now())) {
                throw new BusinessException(
                        isRefresh ? AuthErrorCode.REFRESH_TOKEN_EXPIRED : AuthErrorCode.TOKEN_INVALID,
                        "Token 만료"
                );
            }
            return jwt;
        } catch (final ParseException e) {
            throw new BusinessException(AuthErrorCode.TOKEN_PARSE_FAILED, "Token 파싱 실패");
        } catch (final JOSEException e) {
            throw new BusinessException(
                    isRefresh ? AuthErrorCode.REFRESH_TOKEN_SIGNATURE : AuthErrorCode.ACCESS_TOKEN_SIGNATURE,
                    "서명 검증 실패"
            );
        }
    }
}
