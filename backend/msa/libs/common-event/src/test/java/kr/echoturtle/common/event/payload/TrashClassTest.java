package kr.echoturtle.common.event.payload;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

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

    @Nested
    @DisplayName("fromWireName — alias 매핑")
    class FromWireName {

        @Test
        @DisplayName("[Happy] primary wire name 'plastic_bottle' 로 PLASTIC_BOTTLE 을 조회한다")
        void returnsPlasticBottleForPrimaryWireName() {
            final Optional<TrashClass> result = TrashClass.fromWireName("plastic_bottle");

            assertThat(result).isPresent().hasValue(TrashClass.PLASTIC_BOTTLE);
        }

        @Test
        @DisplayName("[Happy] alias 'PET_BOTTLE' 로 PLASTIC_BOTTLE 을 조회한다")
        void returnsPlasticBottleForPetBottleAlias() {
            final Optional<TrashClass> result = TrashClass.fromWireName("PET_BOTTLE");

            assertThat(result).isPresent().hasValue(TrashClass.PLASTIC_BOTTLE);
        }

        @Test
        @DisplayName("[Happy] alias 'CIGARETTE_BUTT' 로 CIGARETTE 를 조회한다")
        void returnsCigaretteForCigaretteButt() {
            final Optional<TrashClass> result = TrashClass.fromWireName("CIGARETTE_BUTT");

            assertThat(result).isPresent().hasValue(TrashClass.CIGARETTE);
        }

        @Test
        @DisplayName("[Happy] alias 'CIGARETTE' 로 CIGARETTE 를 조회한다")
        void returnsCigaretteForCigaretteAlias() {
            final Optional<TrashClass> result = TrashClass.fromWireName("CIGARETTE");

            assertThat(result).isPresent().hasValue(TrashClass.CIGARETTE);
        }

        @ParameterizedTest(name = "wireName={0}")
        @CsvSource({
                "CIGARETTE_BUTT, CIGARETTE",
                "CIGARETTE, CIGARETTE",
                "BOTTLE_CAP, BOTTLE_CAP",
                "PLASTIC_BAG, PLASTIC_BAG",
                "PAPER, PAPER",
                "PET_BOTTLE, PLASTIC_BOTTLE",
                "PLASTIC_BOTTLE, PLASTIC_BOTTLE",
                "CAN, CAN",
                "PLASTIC_CONTAINER, PLASTIC_CONTAINER",
                "STYROFOAM, STYROFOAM",
                "GLASS_BOTTLE, GLASS_BOTTLE"
        })
        @DisplayName("[Happy] 모든 alias 가 올바른 TrashClass 로 매핑된다")
        void allAliasesMappedCorrectly(final String wireName, final String expectedName) {
            final Optional<TrashClass> result = TrashClass.fromWireName(wireName);

            assertThat(result).isPresent();
            assertThat(result.get().name()).isEqualTo(expectedName);
        }

        @ParameterizedTest(name = "wireName={0}")
        @ValueSource(strings = {"UNKNOWN_TYPE", "TRASH", "pet_bottle_extra", "random"})
        @DisplayName("[Negative] 미지원 wire name 이면 Optional.empty 를 반환한다")
        void returnsEmptyForUnsupportedWireName(final String wireName) {
            assertThat(TrashClass.fromWireName(wireName)).isEmpty();
        }

        @Test
        @DisplayName("[Negative] wireName = null 이면 Optional.empty 를 반환한다")
        void returnsEmptyForNullWireName() {
            assertThat(TrashClass.fromWireName(null)).isEmpty();
        }

        @Test
        @DisplayName("[Negative] wireName = blank 이면 Optional.empty 를 반환한다")
        void returnsEmptyForBlankWireName() {
            assertThat(TrashClass.fromWireName("   ")).isEmpty();
        }

        @Test
        @DisplayName("[Edge] primary wire name 'cigarette' (소문자) 로 CIGARETTE 를 조회한다")
        void returnsCorrectForPrimaryLowercaseWireName() {
            final Optional<TrashClass> result = TrashClass.fromWireName("cigarette");

            assertThat(result).isPresent().hasValue(TrashClass.CIGARETTE);
        }
    }
}
