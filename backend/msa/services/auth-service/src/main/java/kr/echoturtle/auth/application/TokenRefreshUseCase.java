package kr.echoturtle.auth.application;

import java.time.Duration;
import java.time.Instant;
import kr.echoturtle.auth.application.dto.TokenRefreshResponse;
import kr.echoturtle.auth.application.dto.TokenRefreshResult;
import kr.echoturtle.auth.domain.AuthErrorCode;
import kr.echoturtle.auth.infrastructure.jwt.IssuedRefresh;
import kr.echoturtle.auth.infrastructure.jwt.JwtKeyProperties;
import kr.echoturtle.auth.infrastructure.jwt.JwtTokenIssuer;
import kr.echoturtle.auth.infrastructure.jwt.JwtTokenValidator;
import kr.echoturtle.auth.infrastructure.jwt.RefreshClaims;
import kr.echoturtle.auth.infrastructure.persistence.RefreshTokenStore;
import kr.echoturtle.auth.infrastructure.persistence.RotateResult;
import kr.echoturtle.auth.infrastructure.user.UserServiceClient;
import kr.echoturtle.auth.infrastructure.user.UserServiceUnavailableException;
import kr.echoturtle.auth.infrastructure.user.UserSnapshotContext;
import kr.echoturtle.common.web.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Refresh Token Rotation + Reuse Detection 유스케이스.
 *
 * <p>처리 흐름:</p>
 * <ol>
 *   <li>Refresh Token 검증 ({@link JwtTokenValidator#validateRefresh})</li>
 *   <li>user-service snapshot 조회로 role/accountState 최신화 (SoT) — rotation 이전에 수행하여
 *       snapshot 실패 시 refresh family 가 오염되지 않도록 한다 (fail-closed without state mutation).</li>
 *   <li>새 Refresh Token 발급 + Lua 원자 rotation ({@link RefreshTokenStore#rotate})</li>
 *   <li>REUSE_DETECTED 시 Lua 가 원자 정리 완료 — 추가 정리 불필요</li>
 *   <li>새 Access Token 발급</li>
 * </ol>
 *
 * @since 2026-05-10
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TokenRefreshUseCase {

    private final JwtTokenValidator validator;
    private final JwtTokenIssuer issuer;
    private final RefreshTokenStore rtStore;
    private final JwtKeyProperties jwtKeyProperties;
    private final UserServiceClient userServiceClient;

    /**
     * Refresh Token 을 검증하고 Access/Refresh Token 을 갱신한다.
     *
     * <p>반환된 {@link TokenRefreshResult#newRefreshToken()} 은 Cookie 부착 전용이며
     * 응답 body 에 포함하지 않는다.</p>
     *
     * @param refreshToken 갱신에 사용할 Refresh JWT 문자열 (null 또는 blank 이면 REFRESH_TOKEN_FORMAT 예외)
     * @return 갱신된 Access Token 응답 DTO 와 새 Refresh Token 을 포함한 결과
     * @throws BusinessException Cookie 부재(null) 시 REFRESH_TOKEN_FORMAT, rotation 실패 시 REFRESH_TOKEN_REUSE
     * @since 2026-05-10
     */
    public TokenRefreshResult refresh(final String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            throw new BusinessException(AuthErrorCode.REFRESH_TOKEN_FORMAT);
        }
        final RefreshClaims claims = this.validator.validateRefresh(refreshToken);

        // user-service snapshot 조회 — role/accountState 의 신뢰 출처(SoT).
        // rotation 이전에 수행: snapshot 이 4xx/5xx/timeout 으로 실패해도 Redis 의 refresh family 상태가
        // 변하지 않아야 사용자가 동일 refresh token 으로 재시도할 때 reuse 로 오판하지 않는다.
        final UserSnapshotContext snapshot;
        try {
            snapshot = this.userServiceClient.getSnapshot(claims.sub());
        } catch (final UserServiceUnavailableException ex) {
            throw new kr.echoturtle.auth.application.UserServiceUnavailableException(ex.getMessage(), ex);
        }

        final IssuedRefresh newRt = this.issuer.issueRefresh(claims.sub(), claims.fid());
        final Duration ttl = Duration.between(Instant.now(), newRt.expiresAt());
        final RotateResult result = this.rtStore.rotate(
                claims.fid(), claims.jti(), newRt.jti(), claims.sub(), ttl
        );
        switch (result) {
            case ROTATED:
                break;
            case REUSE_DETECTED:
                throw new BusinessException(AuthErrorCode.REFRESH_TOKEN_REUSE);
            case INVALID, FAMILY_NOT_FOUND:
            default:
                throw new BusinessException(AuthErrorCode.REFRESH_TOKEN_REUSE);
        }

        final String newAccess = this.issuer.issueAccess(
                snapshot.userId(), snapshot.role(), snapshot.accountState(), null);
        final TokenRefreshResponse response = new TokenRefreshResponse(
                newAccess,
                "Bearer",
                this.jwtKeyProperties.accessTtlSeconds()
        );
        return new TokenRefreshResult(response, newRt.token());
    }
}
