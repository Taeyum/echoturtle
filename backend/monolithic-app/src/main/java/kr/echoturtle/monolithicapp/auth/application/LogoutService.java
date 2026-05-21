package kr.echoturtle.monolithicapp.auth.application;

import kr.echoturtle.monolithicapp.auth.infrastructure.jwt.JwtTokenValidator;
import kr.echoturtle.monolithicapp.auth.infrastructure.jwt.RefreshClaims;
import kr.echoturtle.monolithicapp.auth.infrastructure.persistence.RefreshTokenStore;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 로그아웃 처리 서비스 — Refresh Token family를 무효화한다.
 *
 * <p>Refresh Token을 검증하여 family ID를 추출한 후 해당 family 전체를 Redis에서 삭제한다.
 * 이후 해당 family의 모든 토큰은 rotation 불가 상태가 된다.</p>
 *
 * <p>설계 근거: docs/03_security.md §2.2</p>
 *
 * @since 2026-04-23
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LogoutService {

    private final JwtTokenValidator validator;
    private final RefreshTokenStore rtStore;

    /**
     * Refresh Token을 검증하고 해당 family를 무효화하여 로그아웃 처리한다.
     *
     * @param refreshToken 무효화할 Refresh JWT 문자열
     * @throws kr.echoturtle.monolithicapp.common.error.BusinessException Refresh Token 형식/서명/만료 오류 시
     * @since 2026-04-23
     */
    public void logout(final String refreshToken) {
        final RefreshClaims claims = this.validator.validateRefresh(refreshToken);
        this.rtStore.invalidateFamily(claims.fid());
    }
}
