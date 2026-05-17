package kr.echoturtle.user.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link NicknamePolicy} 유닛 테스트.
 *
 * <p>Happy:Edge:Negative = 40:30:30 분배.</p>
 */
@DisplayName("NicknamePolicy 유닛 테스트")
class NicknamePolicyTest {

    private final NicknamePolicy sut = new NicknamePolicy();

    @Nested
    @DisplayName("normalize() — 앞뒤 공백 제거")
    class Normalize {

        @Test
        @DisplayName("Happy: 앞뒤 공백이 제거된 닉네임을 반환한다")
        void happy_normalize_trimsWhitespace() {
            String result = sut.normalize("  홍길동  ");

            assertThat(result).isEqualTo("홍길동");
        }

        @Test
        @DisplayName("Happy: 공백 없는 닉네임은 원본을 그대로 반환한다")
        void happy_normalize_noWhitespace_returnsSame() {
            String result = sut.normalize("홍길동");

            assertThat(result).isEqualTo("홍길동");
        }

        @Test
        @DisplayName("Edge: null을 전달하면 null을 반환한다")
        void edge_normalize_null_returnsNull() {
            String result = sut.normalize(null);

            assertThat(result).isNull();
        }

        @Test
        @DisplayName("Edge: 공백만 있는 문자열을 전달하면 빈 문자열을 반환한다")
        void edge_normalize_whitespaceOnly_returnsEmpty() {
            String result = sut.normalize("   ");

            assertThat(result).isEmpty();
        }
    }

    @Nested
    @DisplayName("validateFormat() — 정규식 검증")
    class ValidateFormat {

        @Test
        @DisplayName("Happy: 한글 닉네임(2~10자)은 Success를 반환한다")
        void happy_validateFormat_koreanNickname_success() {
            NicknamePolicy.ValidationResult result = sut.validateFormat("홍길동");

            assertThat(result).isInstanceOf(NicknamePolicy.ValidationResult.Success.class);
            NicknamePolicy.ValidationResult.Success success =
                (NicknamePolicy.ValidationResult.Success) result;
            assertThat(success.normalizedNickname()).isEqualTo("홍길동");
        }

        @Test
        @DisplayName("Happy: 영문 닉네임(2~10자)은 Success를 반환한다")
        void happy_validateFormat_englishNickname_success() {
            NicknamePolicy.ValidationResult result = sut.validateFormat("TurtleHero");

            assertThat(result).isInstanceOf(NicknamePolicy.ValidationResult.Success.class);
        }

        @Test
        @DisplayName("Happy: 한글+영문+숫자 혼합 닉네임(2~10자)은 Success를 반환한다")
        void happy_validateFormat_mixedNickname_success() {
            NicknamePolicy.ValidationResult result = sut.validateFormat("거북이123");

            assertThat(result).isInstanceOf(NicknamePolicy.ValidationResult.Success.class);
        }

        @Test
        @DisplayName("Happy: 숫자로만 이루어진 닉네임(2~10자)은 Success를 반환한다")
        void happy_validateFormat_numericNickname_success() {
            NicknamePolicy.ValidationResult result = sut.validateFormat("12345");

            assertThat(result).isInstanceOf(NicknamePolicy.ValidationResult.Success.class);
        }

        @Test
        @DisplayName("Edge: 닉네임이 정확히 2자이면 Success를 반환한다 (경계값)")
        void edge_validateFormat_exactlyTwoChars_success() {
            NicknamePolicy.ValidationResult result = sut.validateFormat("가나");

            assertThat(result).isInstanceOf(NicknamePolicy.ValidationResult.Success.class);
        }

        @Test
        @DisplayName("Edge: 닉네임이 정확히 10자이면 Success를 반환한다 (경계값)")
        void edge_validateFormat_exactlyTenChars_success() {
            NicknamePolicy.ValidationResult result = sut.validateFormat("가나다라마바사아자차");

            assertThat(result).isInstanceOf(NicknamePolicy.ValidationResult.Success.class);
        }

        @Test
        @DisplayName("Negative: 1자 닉네임은 길이 미달로 Failure를 반환한다")
        void negative_validateFormat_oneChar_failure() {
            NicknamePolicy.ValidationResult result = sut.validateFormat("홍");

            assertThat(result).isInstanceOf(NicknamePolicy.ValidationResult.Failure.class);
            NicknamePolicy.ValidationResult.Failure failure =
                (NicknamePolicy.ValidationResult.Failure) result;
            assertThat(failure.error()).isEqualTo(NicknameFormatError.INVALID_FORMAT);
        }

        @Test
        @DisplayName("Negative: 11자 닉네임은 길이 초과로 Failure를 반환한다")
        void negative_validateFormat_elevenChars_failure() {
            NicknamePolicy.ValidationResult result = sut.validateFormat("가나다라마바사아자차카");

            assertThat(result).isInstanceOf(NicknamePolicy.ValidationResult.Failure.class);
        }

        @Test
        @DisplayName("Negative: 특수문자 포함 닉네임은 Failure를 반환한다")
        void negative_validateFormat_specialChars_failure() {
            NicknamePolicy.ValidationResult result = sut.validateFormat("홍길동!");

            assertThat(result).isInstanceOf(NicknamePolicy.ValidationResult.Failure.class);
        }

        @Test
        @DisplayName("Negative: 공백 포함 닉네임은 Failure를 반환한다")
        void negative_validateFormat_spaceIncluded_failure() {
            NicknamePolicy.ValidationResult result = sut.validateFormat("홍 길동");

            assertThat(result).isInstanceOf(NicknamePolicy.ValidationResult.Failure.class);
        }

        @Test
        @DisplayName("Negative: null 닉네임은 Failure를 반환한다")
        void negative_validateFormat_null_failure() {
            NicknamePolicy.ValidationResult result = sut.validateFormat(null);

            assertThat(result).isInstanceOf(NicknamePolicy.ValidationResult.Failure.class);
        }

        @Test
        @DisplayName("Negative: 빈 문자열은 Failure를 반환한다")
        void negative_validateFormat_empty_failure() {
            NicknamePolicy.ValidationResult result = sut.validateFormat("");

            assertThat(result).isInstanceOf(NicknamePolicy.ValidationResult.Failure.class);
        }
    }
}
