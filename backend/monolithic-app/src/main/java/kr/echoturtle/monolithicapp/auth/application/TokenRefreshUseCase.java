package kr.echoturtle.monolithicapp.auth.application;

import kr.echoturtle.monolithicapp.auth.api.dto.TokenRefreshResponse;
import kr.echoturtle.monolithicapp.auth.application.dto.TokenRefreshResult;
import kr.echoturtle.monolithicapp.auth.error.AuthErrorCode;
import kr.echoturtle.monolithicapp.auth.infrastructure.jwt.IssuedRefresh;
import kr.echoturtle.monolithicapp.auth.infrastructure.jwt.JwtKeyProperties;
import kr.echoturtle.monolithicapp.auth.infrastructure.jwt.JwtTokenIssuer;
import kr.echoturtle.monolithicapp.auth.infrastructure.jwt.JwtTokenValidator;
import kr.echoturtle.monolithicapp.auth.infrastructure.jwt.RefreshClaims;
import kr.echoturtle.monolithicapp.auth.infrastructure.persistence.RefreshTokenStore;
import kr.echoturtle.monolithicapp.auth.infrastructure.persistence.RotateResult;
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
 *   <li>새 Refresh Token 발급 + Lua 원자 rotation ({@link RefreshTokenStore#rotate})</li>
 *   <li>REUSE_DETECTED 시 Lua 가 {@code rt:user:{userId}} Set SREM 및 {@code rt:family:user:{familyId}} reverse key DEL 까지 원자 수행 — 호출자 측 추가 정리 불필요</li>
 *   <li>REUSE_DETECTED / INVALID / FAMILY_NOT_FOUND 시 AUTH_009 예외 발생</li>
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
     * <p>반환된 {@link TokenRefreshResult#newRefreshToken()} 은 Cookie 부착 전용이며
     * 응답 body 에 포함하지 않는다. Controller 는 {@link TokenRefreshResult#response()} 만 body 로 직렬화한다.</p>
     *
     * @param refreshToken 갱신에 사용할 Refresh JWT 문자열
     * @return 갱신된 Access Token 응답 DTO 와 새 Refresh Token 을 포함한 결과
     * @throws BusinessException rotation 실패(재사용 감지, 유효하지 않은 토큰, family 부재) 시 (AUTH_009)
     * @since 2026-04-23
     */
    public TokenRefreshResult refresh(final String refreshToken) {
        final RefreshClaims claims = this.validator.validateRefresh(refreshToken);
        final UserResponse user = this.userService.findById(claims.sub());

        final IssuedRefresh newRt = this.issuer.issueRefresh(claims.sub(), claims.fid());
        final Duration ttl = Duration.between(Instant.now(), newRt.expiresAt());
        final RotateResult result = this.rtStore.rotate(claims.fid(), claims.jti(), newRt.jti(), claims.sub(), ttl);
        switch (result) {
            case ROTATED:
                // 정상 진행
                break;
            case REUSE_DETECTED:
                // Lua 가 이미 active REVOKED + family DEL 처리 완료, 추가 invalidateFamily 불필요
                throw new BusinessException(AuthErrorCode.REFRESH_TOKEN_REUSE);
            case INVALID:
            case FAMILY_NOT_FOUND:
            default:
                throw new BusinessException(AuthErrorCode.REFRESH_TOKEN_REUSE);
        }
        final String newAccess = this.issuer.issueAccess(
                user.id(), user.role(), user.accountState(), user.guestId());
        final TokenRefreshResponse response = new TokenRefreshResponse(
                newAccess, "Bearer", this.jwtKeyProperties.accessTtlSeconds());
        return new TokenRefreshResult(response, newRt.token());
    }
}
