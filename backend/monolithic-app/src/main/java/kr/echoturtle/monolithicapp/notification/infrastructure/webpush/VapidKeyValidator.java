package kr.echoturtle.monolithicapp.notification.infrastructure.webpush;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.Base64;

/**
 * VAPID key 의 base64url 디코딩 가능성 및 길이를 기동 시점에 검증한다.
 *
 * <p>{@code notification.web-push.enabled=true} 일 때만 Bean 이 생성되어 검증이 동작한다.
 * dev/test profile ({@code enabled=false} 기본값) 에서는 Bean 자체가 생성되지 않아
 * VAPID key 부재 상태에서도 애플리케이션이 정상 기동된다.</p>
 *
 * @since 2026-05-07
 */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "notification.web-push", name = "enabled", havingValue = "true")
public class VapidKeyValidator {

    private final WebPushProperties properties;

    /**
     * VAPID 설정의 유효성을 검증하고 실패 시 즉시 애플리케이션 기동을 중단한다.
     *
     * @throws IllegalStateException vapid 설정 누락, key 형식 오류, subject 형식 오류 시
     */
    @PostConstruct
    public void validate() {
        if (this.properties.vapid() == null) {
            throw new IllegalStateException(
                    "notification.web-push.enabled=true 인데 vapid 설정이 누락됨. VAPID public/private/subject 환경변수 확인 필요.");
        }
        final String publicKey = this.properties.vapid().publicKey();
        final String privateKey = this.properties.vapid().privateKey();
        final String subject = this.properties.vapid().subject();

        if (publicKey == null || publicKey.isBlank()
                || privateKey == null || privateKey.isBlank()
                || subject == null || subject.isBlank()) {
            throw new IllegalStateException(
                    "VAPID public-key / private-key / subject 는 enabled=true 환경에서 모두 필수.");
        }
        if (!subject.startsWith("mailto:") && !subject.startsWith("https://")) {
            throw new IllegalStateException("VAPID subject must start with mailto: or https://");
        }
        try {
            final byte[] pub = Base64.getUrlDecoder().decode(publicKey);
            if (pub.length != 65) {
                throw new IllegalStateException(
                        "VAPID public key must decode to 65 bytes (uncompressed P-256), was " + pub.length);
            }
            final byte[] priv = Base64.getUrlDecoder().decode(privateKey);
            if (priv.length != 32) {
                throw new IllegalStateException(
                        "VAPID private key must decode to 32 bytes (raw P-256 scalar), was " + priv.length);
            }
        } catch (final IllegalArgumentException ex) {
            throw new IllegalStateException("VAPID key is not a valid base64url string", ex);
        }
    }
}
