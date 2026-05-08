package kr.echoturtle.monolithicapp.robotcollection.application;

import java.util.Optional;
import kr.echoturtle.monolithicapp.common.trash.TrashReportType;
import kr.echoturtle.monolithicapp.robotcollection.domain.TrashType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@link TrashTypeMapper} 의 robotcollection {@link TrashType} (6종) → {@link TrashReportType} (9종) 매핑을 검증한다.
 *
 * <p>매핑 가능한 4종 (PLASTIC/METAL/PAPER/GLASS) 은 대표 9종 enum 으로 변환되고, ORGANIC/OTHER 는 empty 를 반환한다.
 *
 * @since 2026-05-08
 */
class TrashTypeMapperTest {

    @ParameterizedTest
    @CsvSource({
        "PLASTIC, PLASTIC_BOTTLE",
        "METAL, CAN",
        "PAPER, PAPER",
        "GLASS, GLASS_BOTTLE"
    })
    @DisplayName("매핑 가능한 4종은 대표 9종 enum 으로 변환된다")
    void 매핑_가능한_4종은_대표_9종_enum_으로_변환된다(final TrashType input, final TrashReportType expected) {
        final Optional<TrashReportType> result = TrashTypeMapper.fromTrashType(input);

        assertThat(result).contains(expected);
    }

    @ParameterizedTest
    @EnumSource(value = TrashType.class, names = {"ORGANIC", "OTHER"})
    @DisplayName("ORGANIC 과 OTHER 는 9종에 매핑되지 않아 empty 를 반환한다")
    void ORGANIC_과_OTHER_는_9종에_매핑되지_않아_empty_를_반환한다(final TrashType trashType) {
        final Optional<TrashReportType> result = TrashTypeMapper.fromTrashType(trashType);

        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("null 입력 시 NullPointerException 을 던진다")
    void null_입력_시_NullPointerException_을_던진다() {
        assertThatThrownBy(() -> TrashTypeMapper.fromTrashType(null))
            .isInstanceOf(NullPointerException.class)
            .hasMessageContaining("trashType");
    }
}
