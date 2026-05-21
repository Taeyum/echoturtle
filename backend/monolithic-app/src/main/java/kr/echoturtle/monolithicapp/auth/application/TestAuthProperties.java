package kr.echoturtle.monolithicapp.auth.application;

import jakarta.validation.constraints.AssertTrue;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 테스트 JWT 발급 기능 설정값.
 *
 * @param enabled      테스트 JWT 발급 기능 활성 여부
 * @param key          테스트 토큰 발급 키
 * @param allowedRoles 발급 허용 role 목록
 * @since 2026-05-04
 */
@Validated
@ConfigurationProperties(prefix = "app.test.auth")
public record TestAuthProperties(
        boolean enabled,
        String key,
        Set<String> allowedRoles
) {

    private static final Set<String> DEFAULT_ALLOWED_ROLES = Set.of("USER", "ADMIN", "SUPER_ADMIN");

    public TestAuthProperties {
        allowedRoles = normalizeAllowedRoles(allowedRoles);
    }

    @AssertTrue(message = "app.test.auth.key must be configured when test-auth is enabled")
    public boolean isKeyConfiguredWhenEnabled() {
        return !enabled || (key != null && !key.isBlank());
    }

    private static Set<String> normalizeAllowedRoles(final Set<String> roles) {
        if (roles == null || roles.isEmpty()) {
            return DEFAULT_ALLOWED_ROLES;
        }
        return roles.stream()
                .map(TestAuthProperties::normalizeRole)
                .collect(Collectors.toUnmodifiableSet());
    }

    static String normalizeRole(final String role) {
        if (role == null) {
            return null;
        }
        final String value = role.trim().toUpperCase(Locale.ROOT);
        return value.startsWith("ROLE_") ? value.substring("ROLE_".length()) : value;
    }
}
