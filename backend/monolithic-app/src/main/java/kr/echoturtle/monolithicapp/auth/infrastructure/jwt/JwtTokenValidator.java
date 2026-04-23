package kr.echoturtle.monolithicapp.auth.infrastructure.jwt;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import kr.echoturtle.monolithicapp.auth.error.AuthErrorCode;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.text.ParseException;
import java.time.Instant;
import java.util.UUID;

/**
 * RS256 JWT 서명/만료/issuer 검증기.
 *
 * <p>설계 근거: docs/03_security.md §2.2 / API spec AUTH_006/007/008/010/012/013</p>
 *
 * @since 2026-04-23
 */
@Component
@RequiredArgsConstructor
public class JwtTokenValidator {

    private final RSASSAVerifier verifier;
    private final JwtKeyProperties props;

    /**
     * Access Token을 검증하고 클레임을 반환한다.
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
                    claims.getClaim("guestId") == null ? null : UUID.fromString((String) claims.getClaim("guestId")),
                    jwt.getHeader().getKeyID());
        } catch (final ParseException e) {
            throw new BusinessException(AuthErrorCode.TOKEN_PARSE_FAILED, "Token 클레임 추출 실패");
        }
    }

    /**
     * Refresh Token을 검증하고 클레임을 반환한다.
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
                    claims.getExpirationTime().toInstant());
        } catch (final ParseException e) {
            throw new BusinessException(AuthErrorCode.TOKEN_PARSE_FAILED, "Token 클레임 추출 실패");
        }
    }

    private SignedJWT parseAndVerify(final String token, final boolean isRefresh) {
        try {
            final SignedJWT jwt = SignedJWT.parse(token);
            if (!jwt.verify(this.verifier)) {
                throw new BusinessException(isRefresh
                        ? AuthErrorCode.REFRESH_TOKEN_SIGNATURE
                        : AuthErrorCode.ACCESS_TOKEN_SIGNATURE);
            }
            final JWTClaimsSet claims = jwt.getJWTClaimsSet();
            if (!this.props.issuer().equals(claims.getIssuer())) {
                throw new BusinessException(AuthErrorCode.TOKEN_INVALID, "Issuer 불일치");
            }
            if (claims.getExpirationTime() == null
                    || claims.getExpirationTime().toInstant().isBefore(Instant.now())) {
                throw new BusinessException(isRefresh
                        ? AuthErrorCode.REFRESH_TOKEN_EXPIRED
                        : AuthErrorCode.TOKEN_INVALID, "Token 만료");
            }
            return jwt;
        } catch (final ParseException e) {
            throw new BusinessException(AuthErrorCode.TOKEN_PARSE_FAILED, "Token 파싱 실패");
        } catch (final JOSEException e) {
            throw new BusinessException(isRefresh
                    ? AuthErrorCode.REFRESH_TOKEN_SIGNATURE
                    : AuthErrorCode.ACCESS_TOKEN_SIGNATURE, "서명 검증 실패");
        }
    }
}
