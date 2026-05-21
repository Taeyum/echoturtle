package kr.echoturtle.monolithicapp.notification.infrastructure.persistence;

import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Web Push endpoint 의 SHA-256 해시 생성기.
 *
 * <p>endpoint 원문은 capability URL 이므로 로그·메트릭에 직접 노출할 수 없다.
 * 운영 추적이 필요한 경우 본 클래스의 해시 값만 외부에 노출한다.</p>
 *
 * @since 2026-05-07
 */
@Component
public class EndpointHasher {

    /**
     * endpoint 문자열의 SHA-256 해시를 16진수 문자열로 반환한다.
     *
     * @param endpoint 해시를 계산할 endpoint URL
     * @return 64자리 16진수 SHA-256 해시 문자열
     * @since 2026-05-07
     */
    public String sha256(final String endpoint) {
        try {
            final MessageDigest digest = MessageDigest.getInstance("SHA-256");
            final byte[] bytes = digest.digest(endpoint.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(bytes);
        } catch (final NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 must be available", ex);
        }
    }
}
