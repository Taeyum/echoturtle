package kr.echoturtle.monolithicapp.auth.application;

import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 운영 계열 profile과 test-auth profile이 동시에 켜지는 설정 실수를 차단한다.
 *
 * @since 2026-05-04
 */
@Profile("test-auth")
@Component
public class TestAuthSafetyGuard {

    private static final Set<String> PRODUCTION_PROFILES = Set.of(
            "prod",
            "production",
            "real",
            "live",
            "prd",
            "release"
    );

    public TestAuthSafetyGuard(final Environment environment) {
        final Set<String> activeProfiles = Arrays.stream(environment.getActiveProfiles())
                .map(profile -> profile.toLowerCase(Locale.ROOT))
                .collect(Collectors.toUnmodifiableSet());

        final boolean productionProfileActive = activeProfiles.stream()
                .anyMatch(PRODUCTION_PROFILES::contains);
        if (productionProfileActive) {
            throw new IllegalStateException("test-auth profile must not be enabled with production profile");
        }
    }
}
