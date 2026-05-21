package kr.echoturtle.notification.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/**
 * notification-service 전역 {@link Clock} 빈 설정.
 *
 * <p>테스트에서 {@code Clock.fixed(...)} 로 교체하여 시간 의존 로직을 결정론적으로 검증할 수 있다.</p>
 *
 * @since 2026-05-17
 */
@Configuration
public class NotificationClockConfig {

    /**
     * UTC 시스템 클럭 빈을 등록한다.
     *
     * @return UTC 기준 {@link Clock}
     * @since 2026-05-17
     */
    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
