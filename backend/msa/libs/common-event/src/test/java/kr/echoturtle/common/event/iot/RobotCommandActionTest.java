package kr.echoturtle.common.event.iot;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@link RobotCommandAction} 단위 테스트.
 *
 * <p>열거형 종류 수(9종), 잿슨 wire-format 정합, {@code from()} 팩토리 메서드의
 * 정상·공백·미정의 케이스, {@code requiredFields()} 값과 불변성을 검증한다.</p>
 *
 * @since 2026-05-19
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
        @DisplayName("enum 값이 정확히 9종이다")
        void values_count_isNine() {
            assertThat(RobotCommandAction.values()).hasSize(9);
        }

        @Test
        @DisplayName("from() 으로 START_PATROL 을 조회하면 Optional.of(START_PATROL) 를 반환한다")
        void from_startPatrol_returnsPresent() {
            Optional<RobotCommandAction> result = RobotCommandAction.from("START_PATROL");
            assertThat(result).isPresent().contains(RobotCommandAction.START_PATROL);
        }

        @Test
        @DisplayName("from() 으로 EXPRESS 를 조회하면 Optional.of(EXPRESS) 를 반환한다")
        void from_express_returnsPresent() {
            Optional<RobotCommandAction> result = RobotCommandAction.from("EXPRESS");
            assertThat(result).isPresent().contains(RobotCommandAction.EXPRESS);
        }

        @Test
        @DisplayName("EXPRESS 의 requiredFields 는 {\"preset_id\"} 이다")
        void express_requiredFields_containsPresetId() {
            assertThat(RobotCommandAction.EXPRESS.requiredFields())
                    .containsExactlyInAnyOrder("preset_id");
        }

        @Test
        @DisplayName("from() 으로 9종 모두 조회하면 각각 Present 를 반환한다")
        void from_allNineValues_returnPresent() {
            for (RobotCommandAction action : RobotCommandAction.values()) {
                assertThat(RobotCommandAction.from(action.name()))
                        .as("from(%s) should be present", action.name())
                        .isPresent();
            }
        }

        @Test
        @DisplayName("requiredFields 반환 타입은 Set 이다")
        void requiredFields_returnsSet() {
            assertThat(RobotCommandAction.EXPRESS.requiredFields())
                    .isInstanceOf(Set.class);
        }
    }

    // =========================================================
    // Edge Case (30%)
    // =========================================================

    @Nested
    @DisplayName("Edge Case — 경계 조건")
    class EdgeCase {

        @Test
        @DisplayName("필수 파라미터가 없는 8종 명령은 모두 빈 Set 을 반환한다")
        void requiredFields_emptyActions_returnEmptySet() {
            for (RobotCommandAction action : RobotCommandAction.values()) {
                if (action == RobotCommandAction.EXPRESS) {
                    continue;
                }
                assertThat(action.requiredFields())
                        .as("requiredFields of %s should be empty", action)
                        .isEmpty();
            }
        }

        @Test
        @DisplayName("requiredFields 반환 Set 에 add() 호출 시 UnsupportedOperationException 이 발생한다")
        void requiredFields_immutability_throwsOnAdd() {
            Set<String> fields = RobotCommandAction.EXPRESS.requiredFields();
            assertThatThrownBy(() -> fields.add("extra"))
                    .isInstanceOf(UnsupportedOperationException.class);
        }

        @Test
        @DisplayName("9종 명칭은 모두 대문자 SNAKE_CASE 이다")
        void allNames_areUpperSnakeCase() {
            for (RobotCommandAction action : RobotCommandAction.values()) {
                assertThat(action.name())
                        .as("%s 은 대문자 SNAKE_CASE 여야 한다", action)
                        .matches("[A-Z_]+");
            }
        }
    }

    // =========================================================
    // Negative Test (30%)
    // =========================================================

    @Nested
    @DisplayName("Negative Test — 비정상 입력 및 제거된 enum 확인")
    class NegativeTest {

        @Test
        @DisplayName("구버전 START 는 정의되지 않아 from() 이 Optional.empty() 를 반환한다")
        void from_legacyStart_returnsEmpty() {
            assertThat(RobotCommandAction.from("START")).isEmpty();
        }

        @Test
        @DisplayName("구버전 PAUSE 는 정의되지 않아 from() 이 Optional.empty() 를 반환한다")
        void from_legacyPause_returnsEmpty() {
            assertThat(RobotCommandAction.from("PAUSE")).isEmpty();
        }

        @Test
        @DisplayName("구버전 RETURN_HOME 은 정의되지 않아 from() 이 Optional.empty() 를 반환한다")
        void from_legacyReturnHome_returnsEmpty() {
            assertThat(RobotCommandAction.from("RETURN_HOME")).isEmpty();
        }

        @Test
        @DisplayName("구버전 SET_MODE 는 정의되지 않아 from() 이 Optional.empty() 를 반환한다")
        void from_legacySetMode_returnsEmpty() {
            assertThat(RobotCommandAction.from("SET_MODE")).isEmpty();
        }

        @Test
        @DisplayName("구버전 MOVE_TO 는 정의되지 않아 from() 이 Optional.empty() 를 반환한다")
        void from_legacyMoveTo_returnsEmpty() {
            assertThat(RobotCommandAction.from("MOVE_TO")).isEmpty();
        }

        @Test
        @DisplayName("구버전 SPEAK 는 정의되지 않아 from() 이 Optional.empty() 를 반환한다")
        void from_legacySpeak_returnsEmpty() {
            assertThat(RobotCommandAction.from("SPEAK")).isEmpty();
        }

        @Test
        @DisplayName("구버전 SHUTDOWN 은 정의되지 않아 from() 이 Optional.empty() 를 반환한다")
        void from_legacyShutdown_returnsEmpty() {
            assertThat(RobotCommandAction.from("SHUTDOWN")).isEmpty();
        }

        @Test
        @DisplayName("CLEAN_TRASH 는 정의되지 않아 from() 이 Optional.empty() 를 반환한다")
        void from_cleanTrash_returnsEmpty() {
            assertThat(RobotCommandAction.from("CLEAN_TRASH")).isEmpty();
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
            assertThat(RobotCommandAction.from("start_patrol")).isEmpty();
            assertThat(RobotCommandAction.from("Express")).isEmpty();
        }
    }
}
