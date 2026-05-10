package kr.echoturtle.auth.application;

import kr.echoturtle.auth.infrastructure.jwt.JwtTokenValidator;
import kr.echoturtle.auth.infrastructure.jwt.RefreshClaims;
import kr.echoturtle.auth.infrastructure.persistence.RefreshTokenStore;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 로그아웃 처리 서비스 — Refresh Token family 를 무효화한다.
 *
 * <p>Refresh Token 을 검증하여 family ID 를 추출한 후 해당 family 전체를 Redis 에서 삭제한다.</p>
 *
 * @since 2026-05-10
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LogoutService {

    private final JwtTokenValidator validator;
    private final RefreshTokenStore rtStore;

    /**
     * Refresh Token 을 검증하고 해당 family 를 무효화하여 로그아웃 처리한다.
     *
     * @param refreshToken 무효화할 Refresh JWT 문자열
     * @throws kr.echoturtle.common.web.BusinessException Refresh Token 형식/서명/만료 오류 시
     * @since 2026-05-10
     */
    public void logout(final String refreshToken) {
        final RefreshClaims claims = this.validator.validateRefresh(refreshToken);
        this.rtStore.invalidateFamily(claims.fid());
    }
}
