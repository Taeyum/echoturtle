package kr.echoturtle.monolithicapp.common.config;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 시간 추상화 {@link Clock} 빈을 등록한다.
 *
 * <p>{@link kr.echoturtle.monolithicapp.common.api.ProblemDetailFactory} 등에서
 * {@code OffsetDateTime.now(clock)} 사용을 위해 도입한다.
 * 테스트 환경에서는 {@code Clock.fixed(Instant, ZoneId)}로 주입하여 시간 기반 검증이 가능하다.</p>
 *
 * @since 2026-04-26
 */
@Configuration
public class ClockConfig {

    /**
     * UTC 기준 시스템 Clock 빈을 생성한다.
     *
     * @return UTC 시스템 Clock
     */
    @Bean
    public Clock systemClock() {
        return Clock.systemUTC();
    }
}
