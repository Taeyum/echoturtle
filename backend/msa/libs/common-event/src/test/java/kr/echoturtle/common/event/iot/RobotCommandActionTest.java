package kr.echoturtle.common.event.iot;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@link RobotCommandAction} 단위 테스트.
 *
 * <p>열거형 종류 수, 제거된 값 부재 확인, {@code from()} 팩토리 메서드의
 * 정상·공백·미정의 케이스, {@code requiredFields()} 값과 불변성을 검증한다.</p>
 *
 * @since 2026-05-18
 */
@DisplayName("RobotCommandAction 단위 테스트")
class RobotCommandActionTest {

    // =========================================================
    // Happy Path (40%)
    // =========================================================

    @Nested
    @DisplayName("Happy Path — 정상 조회 및 값 확인")
    class HappyPath {

        @Test
        @DisplayName("각 enum 값이 정확히 10종이다")
        void values_count_isTen() {
            assertThat(RobotCommandAction.values()).hasSize(10);
        }

        @Test
        @DisplayName("from() 으로 START 를 조회하면 Optional.of(START) 를 반환한다")
        void from_start_returnsPresent() {
            Optional<RobotCommandAction> result = RobotCommandAction.from("START");
            assertThat(result).isPresent().contains(RobotCommandAction.START);
        }

        @Test
        @DisplayName("from() 으로 MOVE_TO 를 조회하면 Optional.of(MOVE_TO) 를 반환한다")
        void from_moveTo_returnsPresent() {
            Optional<RobotCommandAction> result = RobotCommandAction.from("MOVE_TO");
            assertThat(result).isPresent().contains(RobotCommandAction.MOVE_TO);
        }

        @Test
        @DisplayName("from() 으로 SPEAK 를 조회하면 Optional.of(SPEAK) 를 반환한다")
        void from_speak_returnsPresent() {
            Optional<RobotCommandAction> result = RobotCommandAction.from("SPEAK");
            assertThat(result).isPresent().contains(RobotCommandAction.SPEAK);
        }

        @Test
        @DisplayName("SET_MODE 의 requiredFields 는 [\"mode\"] 이다")
        void setMode_requiredFields_containsMode() {
            assertThat(RobotCommandAction.SET_MODE.requiredFields())
                    .containsExactly("mode");
        }

        @Test
        @DisplayName("MOVE_TO 의 requiredFields 는 [\"latitude\", \"longitude\"] 이다")
        void moveTo_requiredFields_containsLatLon() {
            assertThat(RobotCommandAction.MOVE_TO.requiredFields())
                    .containsExactly("latitude", "longitude");
        }

        @Test
        @DisplayName("SPEAK 의 requiredFields 는 [\"text\"] 이다")
        void speak_requiredFields_containsText() {
            assertThat(RobotCommandAction.SPEAK.requiredFields())
                    .containsExactly("text");
        }
    }

    // =========================================================
    // Edge Case (30%)
    // =========================================================

    @Nested
    @DisplayName("Edge Case — 경계 조건")
    class EdgeCase {

        @Test
        @DisplayName("requiredFields 가 없는 명령들은 모두 빈 리스트를 반환한다")
        void requiredFields_emptyActions_returnEmptyList() {
            List<RobotCommandAction> emptyFieldActions = List.of(
                    RobotCommandAction.START,
                    RobotCommandAction.STOP,
                    RobotCommandAction.PAUSE,
                    RobotCommandAction.RESUME,
                    RobotCommandAction.RETURN_HOME,
                    RobotCommandAction.EMERGENCY_STOP,
                    RobotCommandAction.SHUTDOWN
            );

            emptyFieldActions.forEach(action ->
                    assertThat(action.requiredFields())
                            .as("requiredFields of %s should be empty", action)
                            .isEmpty()
            );
        }

        @Test
        @DisplayName("requiredFields 반환 리스트에 add() 호출 시 UnsupportedOperationException 이 발생한다")
        void requiredFields_immutability_throwsOnAdd() {
            List<String> fields = RobotCommandAction.SET_MODE.requiredFields();
            assertThatThrownBy(() -> fields.add("extra"))
                    .isInstanceOf(UnsupportedOperationException.class);
        }

        @Test
        @DisplayName("from() 으로 10종 모두 조회하면 각각 Present 를 반환한다")
        void from_allValues_returnPresent() {
            for (RobotCommandAction action : RobotCommandAction.values()) {
                assertThat(RobotCommandAction.from(action.name()))
                        .as("from(%s) should be present", action.name())
                        .isPresent();
            }
        }
    }

    // =========================================================
    // Negative Test (30%)
    // =========================================================

    @Nested
    @DisplayName("Negative Test — 비정상 입력")
    class NegativeTest {

        @Test
        @DisplayName("CLEAN_TRASH 는 정의되지 않아 from() 이 Optional.empty() 를 반환한다")
        void from_cleanTrash_returnsEmpty() {
            Optional<RobotCommandAction> result = RobotCommandAction.from("CLEAN_TRASH");
            assertThat(result).isEmpty();
        }

        @ParameterizedTest(name = "from(\"{0}\") 는 Optional.empty() 를 반환한다")
        @NullAndEmptySource
        @ValueSource(strings = {"   ", "\t", "\n"})
        @DisplayName("from() 에 null 또는 공백 문자열 전달 시 Optional.empty() 를 반환한다")
        void from_nullOrBlank_returnsEmpty(final String value) {
            assertThat(RobotCommandAction.from(value)).isEmpty();
        }

        @Test
        @DisplayName("from() 에 정의되지 않은 값 전달 시 Optional.empty() 를 반환한다")
        void from_unknownValue_returnsEmpty() {
            assertThat(RobotCommandAction.from("INVALID_ACTION")).isEmpty();
            assertThat(RobotCommandAction.from("start")).isEmpty();
            assertThat(RobotCommandAction.from("Stop")).isEmpty();
        }
    }
}
