package kr.echoturtle.monolithicapp.common.security;

import kr.echoturtle.monolithicapp.user.domain.UserRole;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.security.core.GrantedAuthority;

import java.util.Collection;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link UserAuthentication} 의 {@code ROLE_} 접두사 부여 정책을 검증하는 단위 테스트.
 *
 * <p>Spring Security {@code hasRole} 표현식은 내부적으로 {@code ROLE_} 접두사를 붙여 비교하므로,
 * {@link UserAuthentication} 이 정확히 {@code ROLE_{role}} 형식의 {@link GrantedAuthority} 를
 * 단 하나만 부여하는지 회귀 검증한다.</p>
 *
 * @since 2026-04-30
 */
@DisplayName("UserAuthentication ROLE_ 접두사 부여 정책")
class UserAuthenticationTest {

    @Nested
    @DisplayName("정상 role 값이 주어질 때")
    class GivenValidRole {

        @Test
        @DisplayName("role=SUPER_ADMIN 이면 GrantedAuthority 는 ROLE_SUPER_ADMIN 단일")
        void superAdminRoleIsPrefixed() {
            // Given
            final UserPrincipal principal = new UserPrincipal(
                    UUID.randomUUID(), "SUPER_ADMIN", "REGISTERED", null);

            // When
            final UserAuthentication auth = new UserAuthentication(principal);
            final Collection<? extends GrantedAuthority> authorities = auth.getAuthorities();

            // Then
            assertThat(authorities)
                    .extracting(GrantedAuthority::getAuthority)
                    .containsExactly("ROLE_SUPER_ADMIN");
        }

        @ParameterizedTest(name = "role={0} → ROLE_{0}")
        @EnumSource(UserRole.class)
        @DisplayName("모든 유효 role 에 ROLE_ 접두사가 정확히 부여된다")
        void allValidRolesArePrefixed(final UserRole role) {
            // Given
            final UserPrincipal principal = new UserPrincipal(
                    UUID.randomUUID(), role.name(), "REGISTERED", null);

            // When
            final UserAuthentication auth = new UserAuthentication(principal);

            // Then
            assertThat(auth.getAuthorities())
                    .extracting(GrantedAuthority::getAuthority)
                    .containsExactly("ROLE_" + role.name());
        }

        @Test
        @DisplayName("인증 완료 상태(isAuthenticated=true)로 생성된다")
        void authenticationIsMarkedAuthenticated() {
            // Given
            final UserPrincipal principal = new UserPrincipal(
                    UUID.randomUUID(), "USER", "REGISTERED", null);

            // When
            final UserAuthentication auth = new UserAuthentication(principal);

            // Then
            assertThat(auth.isAuthenticated()).isTrue();
        }

        @Test
        @DisplayName("getPrincipal 은 생성 시 전달한 UserPrincipal 을 반환한다")
        void getPrincipalReturnsSameInstance() {
            // Given
            final UserPrincipal principal = new UserPrincipal(
                    UUID.randomUUID(), "USER", "REGISTERED", null);

            // When
            final UserAuthentication auth = new UserAuthentication(principal);

            // Then
            assertThat(auth.getPrincipal()).isSameAs(principal);
        }
    }

    @Nested
    @DisplayName("role 이 null 일 때")
    class GivenNullRole {

        @Test
        @DisplayName("role=null 이면 GrantedAuthority 는 ROLE_USER fallback")
        void nullRoleFallsBackToUser() {
            // Given
            final UserPrincipal principal = new UserPrincipal(
                    UUID.randomUUID(), null, "GUEST", UUID.randomUUID());

            // When
            final UserAuthentication auth = new UserAuthentication(principal);

            // Then
            assertThat(auth.getAuthorities())
                    .extracting(GrantedAuthority::getAuthority)
                    .containsExactly("ROLE_USER");
        }
    }

    @Nested
    @DisplayName("getCredentials 계약")
    class GetCredentials {

        @Test
        @DisplayName("JWT 인증 완료 후 자격증명을 보관하지 않아 null 을 반환한다")
        void credentialsIsNull() {
            // Given
            final UserPrincipal principal = new UserPrincipal(
                    UUID.randomUUID(), "USER", "REGISTERED", null);

            // When
            final UserAuthentication auth = new UserAuthentication(principal);

            // Then
            assertThat(auth.getCredentials()).isNull();
        }
    }
}
