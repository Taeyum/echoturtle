package kr.echoturtle.monolithicapp.auth.application;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link TestAuthProperties} validation tests.
 *
 * @since 2026-05-05
 */
@DisplayName("테스트 인증 설정값")
class TestAuthPropertiesTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    @DisplayName("test-auth 기능이 disabled면 key가 비어 있어도 유효하다")
    void allowsBlankKeyWhenDisabled() {
        final TestAuthProperties properties = new TestAuthProperties(false, "", Set.of("USER"));

        assertThat(validator.validate(properties)).isEmpty();
    }

    @Test
    @DisplayName("test-auth 기능이 enabled인데 key가 비어 있으면 유효하지 않다")
    void rejectsBlankKeyWhenEnabled() {
        final TestAuthProperties properties = new TestAuthProperties(true, " ", Set.of("USER"));

        assertThat(validator.validate(properties))
                .singleElement()
                .satisfies(violation -> {
                    assertThat(violation.getPropertyPath()).hasToString("keyConfiguredWhenEnabled");
                    assertThat(violation.getMessage())
                            .isEqualTo("app.test.auth.key must be configured when test-auth is enabled");
                });
    }

    @Test
    @DisplayName("test-auth 기능이 enabled이고 key가 있으면 유효하다")
    void allowsConfiguredKeyWhenEnabled() {
        final TestAuthProperties properties = new TestAuthProperties(true, "secret", Set.of("USER"));

        assertThat(validator.validate(properties)).isEmpty();
    }
}
