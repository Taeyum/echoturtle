package kr.echoturtle.notification.infrastructure.util;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;

/**
 * Push endpoint 를 SHA-256 해시로 변환하는 유틸 클래스.
 *
 * <p>endpoint / p256dh / auth 는 capability credential 이므로 로그·메트릭에 원문을 노출하면 안 된다.
 * 본 클래스는 endpoint 원문 대신 SHA-256 해시를 반환하여 추적 가능성을 유지하면서
 * credential 유출을 방지한다.</p>
 *
 * <p>스레드 안전: {@link MessageDigest} 인스턴스를 호출마다 새로 생성하므로 공유 상태 없음.</p>
 *
 * @since 2026-05-17
 */
public final class EndpointHasher {

    /** SHA-256 알고리즘 식별자. */
    private static final String SHA_256 = "SHA-256";

    private EndpointHasher() {
    }

    /**
     * endpoint 원문을 SHA-256 해시(hex 소문자)로 변환한다.
     *
     * @param endpoint 해시할 endpoint URL 원문
     * @return SHA-256 해시 hex 문자열 (소문자 64자)
     * @throws IllegalArgumentException endpoint 가 null 인 경우
     * @since 2026-05-17
     */
    public static String hash(final String endpoint) {
        Objects.requireNonNull(endpoint, "endpoint must not be null");
        try {
            final MessageDigest digest = MessageDigest.getInstance(SHA_256);
            final byte[] hashBytes = digest.digest(endpoint.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hashBytes);
        } catch (NoSuchAlgorithmException e) {
            // SHA-256 은 Java SE 명세 필수 알고리즘이므로 실질적으로 발생하지 않는다
            throw new IllegalStateException("SHA-256 algorithm not available", e);
        }
    }

    /**
     * endpoint 원문을 SHA-256 해시의 앞 12자리로 단축한다.
     *
     * <p>로그 등에서 간결하게 식별할 때 사용한다. 해시 충돌 위험이 있으므로
     * 고유 식별자 용도로는 {@link #hash(String)} 를 사용한다.</p>
     *
     * @param endpoint 단축 해시할 endpoint URL 원문
     * @return SHA-256 해시 앞 12자리 (소문자)
     * @since 2026-05-17
     */
    public static String shortHash(final String endpoint) {
        return hash(endpoint).substring(0, 12);
    }
}
