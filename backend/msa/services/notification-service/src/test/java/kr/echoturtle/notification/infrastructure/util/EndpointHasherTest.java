package kr.echoturtle.notification.infrastructure.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

/**
 * EndpointHasher 단위 테스트.
 *
 * @since 2026-05-17
 */
@DisplayName("EndpointHasher 단위 테스트")
class EndpointHasherTest {

    private static final String ENDPOINT = "https://fcm.googleapis.com/fcm/send/test-endpoint";

    @Nested
    @DisplayName("hash")
    class Hash {

        @Test
        @DisplayName("Happy: SHA-256 해시를 소문자 hex 64자로 반환한다")
        void hash_validEndpoint_returns64HexChars() {
            // when
            final String result = EndpointHasher.hash(ENDPOINT);

            // then
            assertThat(result).hasSize(64);
            assertThat(result).matches("[0-9a-f]+");
        }

        @Test
        @DisplayName("Happy: 동일 endpoint 는 항상 같은 해시를 반환한다 (결정론적)")
        void hash_sameEndpoint_returnsSameHash() {
            // when
            final String hash1 = EndpointHasher.hash(ENDPOINT);
            final String hash2 = EndpointHasher.hash(ENDPOINT);

            // then
            assertThat(hash1).isEqualTo(hash2);
        }

        @Test
        @DisplayName("Edge: 다른 endpoint 는 다른 해시를 반환한다")
        void hash_differentEndpoints_returnsDifferentHashes() {
            // when
            final String hash1 = EndpointHasher.hash(ENDPOINT);
            final String hash2 = EndpointHasher.hash(ENDPOINT + "/different");

            // then
            assertThat(hash1).isNotEqualTo(hash2);
        }

        @Test
        @DisplayName("Edge: 빈 문자열도 해시를 반환한다")
        void hash_emptyString_returnsHash() {
            // when
            final String result = EndpointHasher.hash("");

            // then
            assertThat(result).hasSize(64);
        }

        @Test
        @DisplayName("Negative: null 전달 시 NPE 를 던진다")
        void hash_null_throwsNpe() {
            assertThatNullPointerException()
                    .isThrownBy(() -> EndpointHasher.hash(null))
                    .withMessageContaining("endpoint");
        }
    }

    @Nested
    @DisplayName("shortHash")
    class ShortHash {

        @Test
        @DisplayName("Happy: 앞 12자리 해시를 반환한다")
        void shortHash_validEndpoint_returns12Chars() {
            // when
            final String result = EndpointHasher.shortHash(ENDPOINT);

            // then
            assertThat(result).hasSize(12);
        }

        @Test
        @DisplayName("Happy: shortHash 는 hash 의 앞 12자리와 일치한다")
        void shortHash_matchesFirstTwelveCharsOfHash() {
            // when
            final String fullHash = EndpointHasher.hash(ENDPOINT);
            final String shortHash = EndpointHasher.shortHash(ENDPOINT);

            // then
            assertThat(shortHash).isEqualTo(fullHash.substring(0, 12));
        }

        @Test
        @DisplayName("Negative: null 전달 시 NPE 를 던진다")
        void shortHash_null_throwsNpe() {
            assertThatNullPointerException()
                    .isThrownBy(() -> EndpointHasher.shortHash(null));
        }
    }
}
