package kr.echoturtle.monolithicapp.auth.application;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@link TestAuthSafetyGuard} safety policy tests.
 *
 * @since 2026-05-05
 */
@DisplayName("테스트 인증 안전 가드")
class TestAuthSafetyGuardTest {

    @Test
    @DisplayName("운영 profile과 test-auth가 동시에 켜지면 기동을 차단한다")
    void rejectsProductionProfile() {
        final MockEnvironment environment = new MockEnvironment()
                .withProperty("app.test.auth.enabled", "false");
        environment.setActiveProfiles("prod", "test-auth");

        assertThatThrownBy(() -> new TestAuthSafetyGuard(environment))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("test-auth profile must not be enabled with production profile");
    }
}
