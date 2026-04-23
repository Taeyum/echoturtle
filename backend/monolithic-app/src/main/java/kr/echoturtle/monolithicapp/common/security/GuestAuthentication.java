package kr.echoturtle.monolithicapp.common.security;

import org.springframework.security.authentication.AbstractAuthenticationToken;

import java.util.List;

/**
 * 게스트 사용자 인증 토큰.
 *
 * <p>GUEST_SESSION 쿠키 인증 완료 후 SecurityContext에 주입되는 {@link AbstractAuthenticationToken} 구현체.
 * {@code ROLE_GUEST} 권한을 부여한다.</p>
 *
 * @since 2026-04-23
 */
public class GuestAuthentication extends AbstractAuthenticationToken {

    private final GuestPrincipal principal;

    /**
     * GuestPrincipal로 인증 토큰을 생성한다.
     *
     * @param principal 게스트 principal
     */
    public GuestAuthentication(final GuestPrincipal principal) {
        super(List.of(() -> "ROLE_GUEST"));
        this.principal = principal;
        setAuthenticated(true);
    }

    /**
     * 자격증명을 반환한다 (게스트는 자격증명 없음).
     *
     * @return null
     */
    @Override
    public Object getCredentials() {
        return null;
    }

    /**
     * {@link GuestPrincipal}을 반환한다.
     *
     * @return GuestPrincipal
     */
    @Override
    public Object getPrincipal() {
        return this.principal;
    }
}
