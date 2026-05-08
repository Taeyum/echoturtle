package kr.echoturtle.monolithicapp.iot.application;

import kr.echoturtle.monolithicapp.common.trash.TrashReportType;
import kr.echoturtle.monolithicapp.iot.domain.vo.TrashClass;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@link TrashClassMapper} 의 IoT {@link TrashClass} → {@link TrashReportType} enum name 1:1 매핑을 검증한다.
 *
 * @since 2026-05-08
 */
class TrashClassMapperTest {

    @Test
    @DisplayName("CIGARETTE 는 동일 이름의 TrashReportType.CIGARETTE 으로 매핑된다")
    void CIGARETTE_는_동일_이름의_TrashReportType_CIGARETTE_으로_매핑된다() {
        final TrashReportType result = TrashClassMapper.fromTrashClass(TrashClass.CIGARETTE);

        assertThat(result).isEqualTo(TrashReportType.CIGARETTE);
    }

    @ParameterizedTest
    @EnumSource(TrashClass.class)
    @DisplayName("모든 IoT TrashClass 9종은 같은 이름의 TrashReportType 으로 매핑된다")
    void 모든_IoT_TrashClass_9종은_같은_이름의_TrashReportType_으로_매핑된다(final TrashClass trashClass) {
        final TrashReportType result = TrashClassMapper.fromTrashClass(trashClass);

        assertThat(result.name()).isEqualTo(trashClass.name());
    }

    @Test
    @DisplayName("null 입력 시 NullPointerException 을 던진다")
    void null_입력_시_NullPointerException_을_던진다() {
        assertThatThrownBy(() -> TrashClassMapper.fromTrashClass(null))
            .isInstanceOf(NullPointerException.class)
            .hasMessageContaining("trashClass");
    }
}
