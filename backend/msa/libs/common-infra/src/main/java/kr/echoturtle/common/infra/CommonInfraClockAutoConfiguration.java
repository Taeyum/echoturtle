package kr.echoturtle.common.infra;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;

import java.time.Clock;

/**
 * {@link Clock} 빈을 자동 등록하는 Spring Boot auto-configuration.
 *
 * <p>{@code echoturtle.common.infra.clock.enabled=false} 로 비활성화할 수 있다.
 * 기본값은 활성화({@code matchIfMissing = true})이다.</p>
 *
 * <p>테스트 환경에서는 {@link Clock#fixed(java.time.Instant, java.time.ZoneId)} 를 빈으로
 * 등록하면 {@link ConditionalOnMissingBean} 조건에 의해 이 설정의 Clock 이 억제된다.</p>
 *
 * @since 2026-05-10
 */
@AutoConfiguration
@ConditionalOnProperty(
        prefix = "echoturtle.common.infra.clock",
        name = "enabled",
        havingValue = "true",
        matchIfMissing = true
)
public class CommonInfraClockAutoConfiguration {

    /**
     * UTC 기준 시스템 {@link Clock} 빈을 생성한다.
     *
     * <p>애플리케이션 컨텍스트에 {@link Clock} 빈이 이미 존재하면 등록을 건너뛴다.</p>
     *
     * @return UTC 시스템 Clock
     * @since 2026-05-10
     */
    @Bean
    @ConditionalOnMissingBean
    public Clock systemClock() {
        return Clock.systemUTC();
    }
}
