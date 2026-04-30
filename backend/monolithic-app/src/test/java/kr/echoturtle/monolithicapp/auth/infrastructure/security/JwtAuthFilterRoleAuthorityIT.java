package kr.echoturtle.monolithicapp.auth.infrastructure.security;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * {@link kr.echoturtle.monolithicapp.auth.infrastructure.security.JwtAuthFilter} 가
 * JWT claim 의 role 을 {@code ROLE_{role}} 형식의 {@link org.springframework.security.core.GrantedAuthority} 로
 * SecurityContext 에 주입하는지 검증하는 통합 테스트 placeholder.
 *
 * <p>admin 검색 endpoint 신설 후 활성화된다.</p>
 *
 * @since 2026-04-30
 */
@Disabled("admin 검색 endpoint 신설 후 활성화")
@DisplayName("JwtAuthFilter → SecurityContext ROLE 주입 통합 테스트")
class JwtAuthFilterRoleAuthorityIT {

    @Nested
    @DisplayName("SUPER_ADMIN role JWT 로 보호된 admin endpoint 접근")
    class SuperAdminAccess {

        @Test
        @DisplayName("SUPER_ADMIN JWT 로 admin 검색 API 호출 시 200")
        void superAdminCanCallAdminSearch() {
            // TODO admin 검색 endpoint 신설 후 활성화
            //  Given: DB row(role=SUPER_ADMIN) seed + JwtTokenIssuer 로 SUPER_ADMIN role claim 토큰 발급
            //  When:  GET /api/v1/admin/users/search?email=... + Authorization: Bearer {token}
            //  Then:  200 OK + 결과 body
        }
    }

    @Nested
    @DisplayName("하위 role JWT 로 보호된 admin endpoint 접근")
    class InsufficientRoleAccess {

        @Test
        @DisplayName("ADMIN JWT 로 admin 검색 API 호출 시 403")
        void adminCannotCallAdminSearch() {
            // TODO admin 검색 endpoint 신설 후 활성화
            //  Given: DB row(role=ADMIN) seed + ADMIN role claim 토큰 발급
            //  When:  GET /api/v1/admin/users/search?email=...
            //  Then:  403 Forbidden
        }

        @Test
        @DisplayName("USER JWT 로 admin 검색 API 호출 시 403")
        void userCannotCallAdminSearch() {
            // TODO admin 검색 endpoint 신설 후 활성화
            //  Given: DB row(role=USER) seed + USER role claim 토큰 발급
            //  When:  GET /api/v1/admin/users/search?email=...
            //  Then:  403 Forbidden
        }

        @Test
        @DisplayName("인증 없이 admin 검색 API 호출 시 401")
        void unauthenticatedCannotCallAdminSearch() {
            // TODO admin 검색 endpoint 신설 후 활성화
            //  Given: 토큰 없음
            //  When:  GET /api/v1/admin/users/search?email=...
            //  Then:  401 Unauthorized
        }
    }
}
