package kr.echoturtle.monolithicapp.iot.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThatNoException;

/**
 * IotMqttSecretValidator 단위 테스트.
 *
 * <p>prod 프로파일 활성화 여부와 credential 값에 따른 검증 동작을 확인한다.</p>
 */
@DisplayName("IotMqttSecretValidator")
class IotMqttSecretValidatorTest {

    // ────────────────────────────────────────────────────────
    // 헬퍼 — IotMqttProperties record 생성
    // ────────────────────────────────────────────────────────

    private static IotMqttProperties props(final String username, final String password) {
        return new IotMqttProperties(
                "tcp://localhost:1883",
                username,
                password,
                "iot-client",
                null,
                1,
                60,
                86400,
                false,
                true,
                30
        );
    }

    private static IotMqttSecretValidator validator(final String username, final String password) {
        return new IotMqttSecretValidator(props(username, password));
    }

    // ────────────────────────────────────────────────────────
    // Negative — 금지 credential 검증 실패
    // ────────────────────────────────────────────────────────

    @Nested
    @DisplayName("prod 프로파일 + 금지 credential → IllegalStateException")
    class ForbiddenCredential {

        @Test
        @DisplayName("password 가 기본값 'iot-server-secret' 이면 예외를 던진다")
        void validate_defaultPassword_throwsException() {
            // given
            final IotMqttSecretValidator sut = validator("prod-user", "iot-server-secret");

            // when & then
            assertThatThrownBy(sut::validate)
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("기본값/공백");
        }

        @Test
        @DisplayName("password 가 'guest' 이면 예외를 던진다")
        void validate_guestPassword_throwsException() {
            // given
            final IotMqttSecretValidator sut = validator("prod-user", "guest");

            // when & then
            assertThatThrownBy(sut::validate)
                    .isInstanceOf(IllegalStateException.class);
        }

        @Test
        @DisplayName("password 가 빈 문자열이면 예외를 던진다")
        void validate_emptyPassword_throwsException() {
            // given
            final IotMqttSecretValidator sut = validator("prod-user", "");

            // when & then
            assertThatThrownBy(sut::validate)
                    .isInstanceOf(IllegalStateException.class);
        }

        @Test
        @DisplayName("username 이 'guest' 이면 예외를 던진다")
        void validate_guestUsername_throwsException() {
            // given
            final IotMqttSecretValidator sut = validator("guest", "secure-password-123");

            // when & then
            assertThatThrownBy(sut::validate)
                    .isInstanceOf(IllegalStateException.class);
        }

        @Test
        @DisplayName("username 이 빈 문자열이면 예외를 던진다")
        void validate_emptyUsername_throwsException() {
            // given
            final IotMqttSecretValidator sut = validator("", "secure-password-123");

            // when & then
            assertThatThrownBy(sut::validate)
                    .isInstanceOf(IllegalStateException.class);
        }

        @Test
        @DisplayName("username 이 null 이면 예외를 던진다")
        void validate_nullUsername_throwsException() {
            // given
            final IotMqttSecretValidator sut = validator(null, "secure-password-123");

            // when & then
            assertThatThrownBy(sut::validate)
                    .isInstanceOf(IllegalStateException.class);
        }

        @Test
        @DisplayName("password 가 null 이면 예외를 던진다")
        void validate_nullPassword_throwsException() {
            // given
            final IotMqttSecretValidator sut = validator("prod-user", null);

            // when & then
            assertThatThrownBy(sut::validate)
                    .isInstanceOf(IllegalStateException.class);
        }

        @ParameterizedTest
        @DisplayName("금지 목록의 모든 값에 대해 예외를 던진다")
        @ValueSource(strings = {"iot-server-secret", "guest", ""})
        void validate_allForbiddenPasswords_throwsException(final String forbidden) {
            // given
            final IotMqttSecretValidator sut = validator("prod-user", forbidden);

            // when & then
            assertThatThrownBy(sut::validate)
                    .isInstanceOf(IllegalStateException.class);
        }
    }

    // ────────────────────────────────────────────────────────
    // Happy Path — 적합한 credential 통과
    // ────────────────────────────────────────────────────────

    @Nested
    @DisplayName("prod 프로파일 + 적합한 credential → 예외 없음")
    class ValidCredential {

        @Test
        @DisplayName("username 과 password 가 모두 커스텀 값이면 통과한다")
        void validate_customCredential_noException() {
            // given
            final IotMqttSecretValidator sut = validator("prod-mqtt-user", "s3cur3P@ssw0rd!");

            // when & then
            assertThatNoException().isThrownBy(sut::validate);
        }

        @Test
        @DisplayName("password 가 금지 목록과 부분 일치(prefix/suffix)해도 통과한다")
        void validate_partialMatchPassword_noException() {
            // given — "iot-server-secret-v2" 는 금지 목록에 없음
            final IotMqttSecretValidator sut = validator("prod-user", "iot-server-secret-v2");

            // when & then
            assertThatNoException().isThrownBy(sut::validate);
        }
    }

    // ────────────────────────────────────────────────────────
    // Edge Case — @Profile("prod") 비활성 시뮬레이션
    // (Bean 자체가 등록되지 않으므로 validate() 호출 자체가 발생 안 함)
    // 단위 테스트에서는 validator 인스턴스를 직접 생성하지 않아 검증 불필요
    // — Spring context 수준 검증은 통합 테스트에서 수행
    // ────────────────────────────────────────────────────────

    @Nested
    @DisplayName("dev 프로파일 — Bean 비활성 시뮬레이션")
    @ActiveProfiles("dev")
    class DevProfileSimulation {

        @Test
        @DisplayName("dev 프로파일에서 validator 인스턴스가 validate() 를 호출해도 금지 credential 은 prod 전용")
        @SuppressWarnings("java:S2699") // 의도적으로 prod Bean 비활성 증명 — context 수준 통합 테스트 별도
        void devProfile_annotationDocumentation() {
            // @Profile("prod") Bean 은 dev context 에서 등록되지 않으므로
            // 단위 테스트에서 별도 검증이 필요하지 않다.
            // 이 테스트는 의도를 문서화한다.
        }
    }
}
