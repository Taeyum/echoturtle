package kr.echoturtle.monolithicapp.notification.infrastructure.webpush;

import nl.martijndwars.webpush.PushService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.security.GeneralSecurityException;

/**
 * Web Push 발송용 {@link PushService} Bean 구성.
 *
 * <p>{@code notification.web-push.enabled=true} 일 때만 활성화되어 VAPID 키로 초기화된 Bean 을 생성한다.
 * dev/test profile ({@code enabled=false} 기본값) 에서는 본 Bean 이 생성되지 않아
 * VAPID key 부재 상태에서도 애플리케이션이 정상 기동된다.</p>
 *
 * @since 2026-05-07
 */
@Configuration
@EnableConfigurationProperties(WebPushProperties.class)
@ConditionalOnProperty(prefix = "notification.web-push", name = "enabled", havingValue = "true")
public class WebPushSenderConfig {

    /**
     * VAPID key 로 초기화된 {@link PushService} Bean 을 생성한다.
     *
     * @param properties Web Push 설정 (vapid.publicKey / privateKey / subject 포함)
     * @return 초기화된 PushService
     * @throws GeneralSecurityException VAPID key 파싱 실패 시
     * @since 2026-05-07
     */
    @Bean
    public PushService pushService(final WebPushProperties properties)
            throws GeneralSecurityException {
        final WebPushProperties.Vapid vapid = properties.vapid();
        return new PushService(vapid.publicKey(), vapid.privateKey(), vapid.subject());
    }
}
