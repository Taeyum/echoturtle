package kr.echoturtle.monolithicapp.auth.application;

import kr.echoturtle.monolithicapp.auth.api.dto.TokenRefreshResponse;
import kr.echoturtle.monolithicapp.auth.error.AuthErrorCode;
import kr.echoturtle.monolithicapp.auth.infrastructure.jwt.IssuedRefresh;
import kr.echoturtle.monolithicapp.auth.infrastructure.jwt.JwtKeyProperties;
import kr.echoturtle.monolithicapp.auth.infrastructure.jwt.JwtTokenIssuer;
import kr.echoturtle.monolithicapp.auth.infrastructure.jwt.JwtTokenValidator;
import kr.echoturtle.monolithicapp.auth.infrastructure.jwt.RefreshClaims;
import kr.echoturtle.monolithicapp.auth.infrastructure.persistence.RefreshTokenStore;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.user.application.UserService;
import kr.echoturtle.monolithicapp.user.dto.UserResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

/**
 * Refresh Token Rotation + Reuse Detection 유스케이스.
 *
 * <p>처리 흐름:</p>
 * <ol>
 *   <li>Refresh Token 검증 ({@link JwtTokenValidator#validateRefresh})</li>
 *   <li>사용자 조회 ({@link UserService#findById})</li>
 *   <li>새 Refresh Token 발급 + rotation ({@link RefreshTokenStore#rotate})</li>
 *   <li>rotate=false이면 family 무효화 후 AUTH_009 예외 발생</li>
 * </ol>
 *
 * <p>설계 근거: docs/03_security.md §2.2, API spec AUTH_009</p>
 *
 * @since 2026-04-23
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TokenRefreshUseCase {

    private final JwtTokenValidator validator;
    private final JwtTokenIssuer issuer;
    private final RefreshTokenStore rtStore;
    private final UserService userService;
    private final JwtKeyProperties jwtKeyProperties;

    /**
     * Refresh Token을 검증하고 Access/Refresh Token을 갱신한다.
     *
     * @param refreshToken 갱신에 사용할 Refresh JWT 문자열
     * @return 새로 발급된 토큰 쌍 응답
     * @throws BusinessException Refresh Token 재사용 감지 시 (AUTH_009)
     * @since 2026-04-23
     */
    public TokenRefreshResponse refresh(final String refreshToken) {
        final RefreshClaims claims = this.validator.validateRefresh(refreshToken);
        final UserResponse user = this.userService.findById(claims.sub());

        final IssuedRefresh newRt = this.issuer.issueRefresh(claims.sub(), claims.fid());
        final Duration ttl = Duration.between(Instant.now(), newRt.expiresAt());
        final boolean ok = this.rtStore.rotate(claims.fid(), claims.jti(), newRt.jti(), ttl);
        if (!ok) {
            this.rtStore.invalidateFamily(claims.fid());
            throw new BusinessException(AuthErrorCode.REFRESH_TOKEN_REUSE);
        }
        final String newAccess = this.issuer.issueAccess(
                user.id(), user.role(), user.accountState(), user.guestId());
        return new TokenRefreshResponse(
                newAccess, newRt.token(), "Bearer", this.jwtKeyProperties.accessTtlSeconds(),
                false, false);
    }
}
