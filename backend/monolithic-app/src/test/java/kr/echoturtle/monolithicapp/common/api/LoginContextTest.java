package kr.echoturtle.monolithicapp.common.api;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link LoginContext#fromRequestUri(String)} 단위 테스트.
 */
@DisplayName("LoginContext.fromRequestUri")
class LoginContextTest {

    @Nested
    @DisplayName("Happy Path: 각 URL prefix 에 대해 올바른 컨텍스트를 반환한다")
    class HappyPath {

        @ParameterizedTest(name = "[{index}] {0} → {1}")
        @CsvSource({
            "/api/v1/raids/1/chat,        CHAT",
            "/api/v1/raids/1/photos,      PHOTO",
            "/api/v1/users/me,            MYINFO",
            "/api/v1/turtles/1,           MYTURTLE",
            "/api/v1/ranking,             RANKING",
            "/api/v1/walk-in,             WALK_IN",
            "/api/v1/qr/verify,           QR_VERIFY",
            "/api/v1/share/card,          SHARE_CARD",
            "/api/v1/raids/1,             RESERVATION",
        })
        void 각_URL_prefix에_맞는_컨텍스트를_반환한다(String uri, LoginContext expected) {
            assertThat(LoginContext.fromRequestUri(uri.trim())).isEqualTo(expected);
        }

        @Test
        @DisplayName("매칭 경로 없으면 HOME 을 반환한다")
        void 매칭_경로_없으면_HOME을_반환한다() {
            assertThat(LoginContext.fromRequestUri("/api/v1/unknown")).isEqualTo(LoginContext.HOME);
        }
    }

    @Nested
    @DisplayName("Edge Case: 경계 입력에 대해 안전하게 동작한다")
    class EdgeCase {

        @ParameterizedTest
        @NullSource
        @DisplayName("null 입력 시 HOME 을 반환한다")
        void null_입력시_HOME을_반환한다(String uri) {
            assertThat(LoginContext.fromRequestUri(uri)).isEqualTo(LoginContext.HOME);
        }

        @Test
        @DisplayName("빈 문자열 입력 시 HOME 을 반환한다")
        void 빈_문자열_입력시_HOME을_반환한다() {
            assertThat(LoginContext.fromRequestUri("")).isEqualTo(LoginContext.HOME);
        }

        @Test
        @DisplayName("/chat 이 /raids 보다 먼저 매칭되어 CHAT 을 반환한다")
        void chat_우선순위_검사() {
            // /raids/1/chat 은 /chat 매칭이 먼저 평가되어 CHAT 반환
            assertThat(LoginContext.fromRequestUri("/api/v1/raids/1/chat")).isEqualTo(LoginContext.CHAT);
        }

        @Test
        @DisplayName("/photos 는 /turtles 보다 먼저 매칭된다")
        void photos_우선순위_검사() {
            assertThat(LoginContext.fromRequestUri("/api/v1/raids/1/photos")).isEqualTo(LoginContext.PHOTO);
        }
    }

    @Nested
    @DisplayName("Negative: 유사하지만 다른 경로에 대해 오탐하지 않는다")
    class NegativeCase {

        @ParameterizedTest(name = "[{index}] {0} → HOME")
        @ValueSource(strings = {
            "/api/v1/admin",
            "/api/v1/robots",
            "/health",
            "/actuator/info",
        })
        void 관련없는_경로는_HOME을_반환한다(String uri) {
            assertThat(LoginContext.fromRequestUri(uri)).isEqualTo(LoginContext.HOME);
        }
    }
}
