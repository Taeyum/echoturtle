package kr.echoturtle.monolithicapp.notification.infrastructure.webpush;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Web Push sender 관련 설정.
 *
 * <p>v1.2 P1-1 — {@code @Validated} 및 nested {@code @NotBlank} 미적용 (loose schema).
 * {@code enabled=false} 인 dev/test profile 에서는 vapid/sender 가 누락되어도 기동 가능.
 * 실제 VAPID key 형식 검증은 {@link VapidKeyValidator} {@code @PostConstruct} (enabled=true 시점에만) 에서 수행한다.</p>
 *
 * @since 2026-05-07
 */
@ConfigurationProperties(prefix = "notification.web-push")
public record WebPushProperties(
        boolean enabled,
        Vapid vapid,
        Sender sender
) {

    /**
     * VAPID 키쌍 및 발신자 식별 subject 설정.
     *
     * @since 2026-05-07
     */
    public record Vapid(
            String publicKey,
            String privateKey,
            String subject
    ) {}

    /**
     * Web Push 발송 동작 설정.
     *
     * @since 2026-05-07
     */
    public record Sender(
            int ttlSeconds,
            Retry retry,
            int failureThreshold,
            Cleanup cleanup
    ) {}

    /**
     * 발송 실패 시 재시도 정책.
     *
     * @since 2026-05-07
     */
    public record Retry(
            int maxAttempts,
            Duration initialBackoff,
            Duration maxBackoff
    ) {}

    /**
     * 만료/장기실패 구독 정리 스케줄러 설정.
     *
     * @since 2026-05-07
     */
    public record Cleanup(String cron, Duration lockAtMost) {}
}
