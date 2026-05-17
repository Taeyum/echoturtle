package kr.echoturtle.monolithicapp.iot.domain.vo;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("RobotCommandAction")
class RobotCommandActionTest {

    @Test
    @DisplayName("from() 가 명세 11종 이름을 모두 인식한다")
    void from_recognisesAll11Names() {
        final String[] names = {
                "START_PATROL", "STOP", "END_PLOGGING", "EMERGENCY_STOP", "RESUME",
                "CLEAN_TRASH", "RETURN_TO_POINT", "SET_MODE_MANUAL", "SET_MODE_AUTO",
                "SPEAK", "EXPRESS"
        };
        for (final String n : names) {
            assertThat(RobotCommandAction.from(n)).isPresent();
        }
    }

    @Test
    @DisplayName("미지원 이름은 empty")
    void from_unsupported_returnsEmpty() {
        assertThat(RobotCommandAction.from("WEIRD_ACTION")).isEmpty();
        assertThat(RobotCommandAction.from("")).isEmpty();
        assertThat(RobotCommandAction.from(null)).isEmpty();
        assertThat(RobotCommandAction.from("start_patrol")).isEmpty(); // 대소문자 strict
    }

    @Test
    @DisplayName("CLEAN_TRASH 의 requiredFields = {trash_id, cleaning_method, position}")
    void cleanTrash_requiredFields() {
        assertThat(RobotCommandAction.CLEAN_TRASH.requiredFields())
                .containsExactlyInAnyOrder("trash_id", "cleaning_method", "position");
    }

    @Test
    @DisplayName("SPEAK 는 text 만, EXPRESS 는 expression 만")
    void speak_express_requiredFields() {
        assertThat(RobotCommandAction.SPEAK.requiredFields()).containsExactly("text");
        assertThat(RobotCommandAction.EXPRESS.requiredFields()).containsExactly("expression");
    }

    @Test
    @DisplayName("data 가 필요 없는 action 들은 requiredFields 가 빈 집합")
    void noDataActions_emptyRequiredFields() {
        assertThat(RobotCommandAction.START_PATROL.requiredFields()).isEmpty();
        assertThat(RobotCommandAction.STOP.requiredFields()).isEmpty();
        assertThat(RobotCommandAction.EMERGENCY_STOP.requiredFields()).isEmpty();
        assertThat(RobotCommandAction.RESUME.requiredFields()).isEmpty();
        assertThat(RobotCommandAction.RETURN_TO_POINT.requiredFields()).isEmpty();
        assertThat(RobotCommandAction.END_PLOGGING.requiredFields()).isEmpty();
        assertThat(RobotCommandAction.SET_MODE_MANUAL.requiredFields()).isEmpty();
        assertThat(RobotCommandAction.SET_MODE_AUTO.requiredFields()).isEmpty();
    }
}
