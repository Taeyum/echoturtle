package kr.echoturtle.monolithicapp.engagement.application;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class QrTokenHasherTest {

    private final QrTokenHasher qrTokenHasher = new QrTokenHasher();

    @Test
    @DisplayName("32 byte random raw token을 URL-safe Base64 문자열로 생성한다")
    void generateRawToken_returnsUrlSafeRandomToken() {
        final String token = this.qrTokenHasher.generateRawToken();

        assertThat(token)
                .hasSize(43)
                .matches("^[A-Za-z0-9_-]+$");
    }

    @Test
    @DisplayName("raw token을 SHA-256 hex hash로 비교한다")
    void matches_comparesSha256Hash() {
        final String rawToken = "raw-token";
        final String hash = this.qrTokenHasher.hash(rawToken);

        assertThat(hash).hasSize(64);
        assertThat(this.qrTokenHasher.matches(rawToken, hash)).isTrue();
        assertThat(this.qrTokenHasher.matches("other-token", hash)).isFalse();
    }
}
