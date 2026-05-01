package kr.echoturtle.monolithicapp.engagement.application;

import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Objects;

/**
 * Generates active QR raw tokens and hashes them for persistence.
 *
 * @since 2026-05-02
 */
@Component
public class QrTokenHasher {

    private static final int TOKEN_BYTES = 32;
    private static final Base64.Encoder TOKEN_ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final HexFormat HEX = HexFormat.of();

    private final SecureRandom secureRandom = new SecureRandom();

    public String generateRawToken() {
        final byte[] bytes = new byte[TOKEN_BYTES];
        this.secureRandom.nextBytes(bytes);
        return TOKEN_ENCODER.encodeToString(bytes);
    }

    public String hash(final String rawToken) {
        Objects.requireNonNull(rawToken, "rawToken must not be null");
        final MessageDigest digest = sha256();
        return HEX.formatHex(digest.digest(rawToken.getBytes(StandardCharsets.UTF_8)));
    }

    public boolean matches(final String rawToken, final String expectedHash) {
        if (rawToken == null || expectedHash == null) {
            return false;
        }
        final byte[] actual = this.hash(rawToken).getBytes(StandardCharsets.US_ASCII);
        final byte[] expected = expectedHash.getBytes(StandardCharsets.US_ASCII);
        return MessageDigest.isEqual(actual, expected);
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm is not available", e);
        }
    }
}
