package kr.echoturtle.robotcollection.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/**
 * {@link Clock} 빈 등록 설정.
 *
 * <p>시각 의존성을 {@link Clock}으로 추상화하여 테스트 시 고정 시각을 주입할 수 있도록 한다.
 * 프로덕션 환경에서는 시스템 UTC Clock 을 사용한다.</p>
 *
 * @since 2026-05-16
 */
@Configuration
public class ClockConfig {

    /**
     * 시스템 UTC 기반 {@link Clock}을 등록한다.
     *
     * @return UTC Clock 인스턴스
     * @since 2026-05-16
     */
    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
