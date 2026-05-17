package kr.echoturtle.common.event.payload;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link TrashClass} 단위 테스트.
 *
 * @since 2026-05-17
 */
@DisplayName("TrashClass")
class TrashClassTest {

    @Nested
    @DisplayName("fromClassId")
    class FromClassId {

        @ParameterizedTest(name = "classId={0} → wireName={1}")
        @CsvSource({
                "0, cigarette",
                "1, bottle_cap",
                "2, plastic_bag",
                "3, paper",
                "4, plastic_bottle",
                "5, can",
                "6, plastic_container",
                "7, styrofoam",
                "8, glass_bottle"
        })
        @DisplayName("[Happy] 유효한 classId 0~8 각각 올바른 wireName 을 반환한다")
        void returnsCorrectWireNameForValidClassId(final int classId, final String expectedWireName) {
            // When
            final Optional<TrashClass> result = TrashClass.fromClassId(classId);

            // Then
            assertThat(result).isPresent();
            assertThat(result.get().wireName()).isEqualTo(expectedWireName);
            assertThat(result.get().classId()).isEqualTo(classId);
        }

        @Test
        @DisplayName("[Edge] classId = 0 (최솟값) 을 정상 조회한다")
        void returnsTrashClassForMinBoundary() {
            assertThat(TrashClass.fromClassId(0))
                    .isPresent()
                    .hasValue(TrashClass.CIGARETTE);
        }

        @Test
        @DisplayName("[Edge] classId = 8 (최댓값) 을 정상 조회한다")
        void returnsTrashClassForMaxBoundary() {
            assertThat(TrashClass.fromClassId(8))
                    .isPresent()
                    .hasValue(TrashClass.GLASS_BOTTLE);
        }

        @Test
        @DisplayName("[Negative] classId = -1 이면 Optional.empty 를 반환한다")
        void returnsEmptyForNegativeClassId() {
            assertThat(TrashClass.fromClassId(-1)).isEmpty();
        }

        @Test
        @DisplayName("[Negative] classId = 9 (범위 초과) 이면 Optional.empty 를 반환한다")
        void returnsEmptyForOutOfRangeClassId() {
            assertThat(TrashClass.fromClassId(9)).isEmpty();
        }

        @Test
        @DisplayName("[Negative] classId = null 이면 Optional.empty 를 반환한다")
        void returnsEmptyForNullClassId() {
            assertThat(TrashClass.fromClassId(null)).isEmpty();
        }
    }

    @Nested
    @DisplayName("classId / wireName 조회")
    class Accessors {

        @Test
        @DisplayName("[Happy] classId() 와 wireName() 이 정확한 값을 반환한다")
        void accessorsReturnCorrectValues() {
            assertThat(TrashClass.PLASTIC_BOTTLE.classId()).isEqualTo(4);
            assertThat(TrashClass.PLASTIC_BOTTLE.wireName()).isEqualTo("plastic_bottle");
        }

        @Test
        @DisplayName("[Happy] 9개 enum 상수가 모두 정의되어 있다")
        void allNineConstantsDefined() {
            assertThat(TrashClass.values()).hasSize(9);
        }
    }
}
