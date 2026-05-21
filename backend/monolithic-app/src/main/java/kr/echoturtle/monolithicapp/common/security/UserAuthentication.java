package kr.echoturtle.monolithicapp.common.security;

import org.springframework.security.authentication.AbstractAuthenticationToken;

import java.util.List;

/**
 * JWT 인증 완료 후 SecurityContext에 주입되는 인증된 사용자 인증 토큰.
 *
 * <p>{@code ROLE_{role}} 권한을 부여한다. role이 null인 경우 {@code ROLE_USER}로 fallback한다.</p>
 *
 * @since 2026-04-23
 */
public class UserAuthentication extends AbstractAuthenticationToken {

    private final UserPrincipal principal;

    /**
     * UserPrincipal로 인증 토큰을 생성한다.
     *
     * @param principal 인증된 사용자 principal
     */
    public UserAuthentication(final UserPrincipal principal) {
        super(List.of(() -> "ROLE_" + (principal.role() == null ? "USER" : principal.role())));
        this.principal = principal;
        setAuthenticated(true);
    }

    /**
     * 자격증명을 반환한다 (JWT 인증 후에는 자격증명 미보관).
     *
     * @return null
     */
    @Override
    public Object getCredentials() {
        return null;
    }

    /**
     * {@link UserPrincipal}을 반환한다.
     *
     * @return UserPrincipal
     */
    @Override
    public Object getPrincipal() {
        return this.principal;
    }

    @Override
    public String getName() {
        return this.principal.userId().toString();
    }
}
