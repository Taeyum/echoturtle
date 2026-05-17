package kr.echoturtle.engagement.application;

import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

/**
 * 호스트 QR 토큰 생성 컴포넌트 — raw 토큰 생성과 SHA-256 hash 변환을 담당한다.
 *
 * <p>raw 토큰은 {@link SecureRandom} 32 bytes 를 Base64URL 인코딩하여 생성한다.
 * DB 저장용 hash 는 raw 토큰의 SHA-256 hex 값으로 변환한다.</p>
 *
 * @since 2026-05-17
 */
@Component
public class HostQrTokenGenerator {

    private static final int TOKEN_BYTES = 32;

    private final SecureRandom secureRandom = new SecureRandom();

    /**
     * 암호학적으로 안전한 raw QR 토큰을 생성한다.
     *
     * <p>{@link SecureRandom} 32 bytes 를 Base64URL 인코딩(padding 제거)하여 반환한다.
     * 생성된 토큰은 1회 노출 후 재조회 불가 — 호출자는 즉시 QR 코드로 렌더링해야 한다.</p>
     *
     * @return URL-safe Base64 인코딩된 raw QR 토큰 (43자)
     * @since 2026-05-17
     */
    public String generateRawToken() {
        final byte[] bytes = new byte[TOKEN_BYTES];
        this.secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /**
     * raw 토큰을 SHA-256 hex 문자열로 변환한다.
     *
     * <p>DB 에 저장되는 hash 값으로, raw 토큰은 DB 에 저장하지 않는다.
     * 클라이언트가 제출한 raw 토큰을 동일하게 hash 하여 DB 값과 비교함으로써 검증한다.</p>
     *
     * @param rawToken hash 를 계산할 raw QR 토큰
     * @return SHA-256 hex 문자열 (64자)
     * @throws IllegalStateException SHA-256 알고리즘을 사용할 수 없는 경우
     * @since 2026-05-17
     */
    public String hashToken(final String rawToken) {
        try {
            final MessageDigest digest = MessageDigest.getInstance("SHA-256");
            final byte[] hashBytes = digest.digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hashBytes);
        } catch (final NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 알고리즘을 사용할 수 없습니다", e);
        }
    }
}
