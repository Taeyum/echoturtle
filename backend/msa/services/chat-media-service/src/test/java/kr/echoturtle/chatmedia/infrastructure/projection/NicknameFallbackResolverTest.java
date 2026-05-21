package kr.echoturtle.chatmedia.infrastructure.projection;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * NicknameFallbackResolver 단위 테스트.
 *
 * <p>테스트 비율: Happy 40 : Edge 30 : Negative 30</p>
 *
 * @since 2026-05-19
 */
@DisplayName("NicknameFallbackResolver")
class NicknameFallbackResolverTest {

    private static final String FALLBACK_PREFIX = "사용자-";

    // ─────────────────────────────────────────────────────────────────
    // Happy Path
    // ─────────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy Path")
    class HappyPath {

        @Test
        @DisplayName("정상 닉네임 → 그대로 반환")
        void resolve_validNickname_returnsAsIs() {
            // Given
            final UUID senderId = UUID.randomUUID();
            final String nickname = "홍길동";

            // When
            final String result = NicknameFallbackResolver.resolve(senderId, nickname);

            // Then
            assertThat(result).isEqualTo("홍길동");
        }

        @Test
        @DisplayName("영문 닉네임 → 그대로 반환")
        void resolve_englishNickname_returnsAsIs() {
            // Given
            final UUID senderId = UUID.randomUUID();
            final String nickname = "turtle_user";

            // When
            final String result = NicknameFallbackResolver.resolve(senderId, nickname);

            // Then
            assertThat(result).isEqualTo("turtle_user");
        }

        @Test
        @DisplayName("1자 닉네임 → blank 아님이므로 그대로 반환")
        void resolve_singleCharNickname_returnsAsIs() {
            // Given
            final UUID senderId = UUID.randomUUID();
            final String nickname = "A";

            // When
            final String result = NicknameFallbackResolver.resolve(senderId, nickname);

            // Then
            assertThat(result).isEqualTo("A");
        }
    }

    // ─────────────────────────────────────────────────────────────────
    // Edge Case
    // ─────────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge Case")
    class EdgeCase {

        @Test
        @DisplayName("blank 닉네임 (공백만) → fallback 반환")
        void resolve_blankNickname_returnsFallback() {
            // Given
            final UUID senderId = UUID.randomUUID();
            final String blank = "  ";

            // When
            final String result = NicknameFallbackResolver.resolve(senderId, blank);

            // Then
            assertThat(result).startsWith(FALLBACK_PREFIX);
            assertThat(result).contains(senderId.toString().substring(0, 8));
        }

        @Test
        @DisplayName("빈 문자열 닉네임 → fallback 반환")
        void resolve_emptyStringNickname_returnsFallback() {
            // Given
            final UUID senderId = UUID.randomUUID();

            // When
            final String result = NicknameFallbackResolver.resolve(senderId, "");

            // Then
            assertThat(result).startsWith(FALLBACK_PREFIX);
        }

        @Test
        @DisplayName("fallback 결과에 senderId 앞 8자리가 포함된다")
        void resolve_null_fallbackContainsFirst8CharsOfSenderId() {
            // Given
            final UUID senderId = UUID.fromString("550e8400-e29b-41d4-a716-446655440000");
            final String expected = FALLBACK_PREFIX + "550e8400";

            // When
            final String result = NicknameFallbackResolver.resolve(senderId, null);

            // Then
            assertThat(result).isEqualTo(expected);
        }
    }

    // ─────────────────────────────────────────────────────────────────
    // Negative Case
    // ─────────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative Case")
    class NegativeCase {

        @Test
        @DisplayName("null 닉네임 → fallback 반환")
        void resolve_nullNickname_returnsFallback() {
            // Given
            final UUID senderId = UUID.randomUUID();

            // When
            final String result = NicknameFallbackResolver.resolve(senderId, null);

            // Then
            assertThat(result).startsWith(FALLBACK_PREFIX);
            assertThat(result).isNotNull();
        }

        @Test
        @DisplayName("탭 문자만 있는 닉네임 → blank 로 판정되어 fallback 반환")
        void resolve_tabOnlyNickname_returnsFallback() {
            // Given
            final UUID senderId = UUID.randomUUID();
            final String tabOnly = "\t";

            // When
            final String result = NicknameFallbackResolver.resolve(senderId, tabOnly);

            // Then
            assertThat(result).startsWith(FALLBACK_PREFIX);
        }

        @Test
        @DisplayName("개행 문자만 있는 닉네임 → blank 로 판정되어 fallback 반환")
        void resolve_newlineOnlyNickname_returnsFallback() {
            // Given
            final UUID senderId = UUID.randomUUID();
            final String newlineOnly = "\n";

            // When
            final String result = NicknameFallbackResolver.resolve(senderId, newlineOnly);

            // Then
            assertThat(result).startsWith(FALLBACK_PREFIX);
        }
    }
}
