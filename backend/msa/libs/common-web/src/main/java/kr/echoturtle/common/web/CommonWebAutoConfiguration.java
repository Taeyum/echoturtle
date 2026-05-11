package kr.echoturtle.common.web;

import java.time.Clock;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

/**
 * common-web 모듈의 Spring Boot auto-configuration.
 *
 * <p>{@code echoturtle.common.web.enabled=true}(기본값 true)일 때 활성화된다.
 * ProblemDetail 응답 팩토리, Correlation ID 필터를 자동 등록하고
 * {@link GlobalExceptionHandler}를 advice로 import한다.</p>
 *
 * <p>{@link GlobalExceptionHandler}는 {@code @RestControllerAdvice}가 advice 등록의
 * 본질적 역할을 수행하므로 {@code @Bean}이 아닌 {@code @Import}로 명시 등록한다.</p>
 *
 * <p>common-infra의 ClockConfig가 없는 서비스를 위해 UTC 기준 시스템 {@link Clock}을
 * fallback으로 자동 등록한다. common-infra가 이미 Clock 빈을 등록한 경우에는 해당 빈이 우선한다.</p>
 *
 * @since 2026-05-10
 */
@AutoConfiguration
@ConditionalOnProperty(
        prefix = "echoturtle.common.web",
        name = "enabled",
        havingValue = "true",
        matchIfMissing = true)
@Import(GlobalExceptionHandler.class)
public class CommonWebAutoConfiguration {

    /**
     * common-infra의 ClockConfig가 없는 서비스를 위한 UTC 기준 시스템 Clock fallback 빈을 등록한다.
     *
     * <p>다른 모듈이 Clock 빈을 이미 등록한 경우 해당 빈이 우선하고 본 빈은 등록되지 않는다.</p>
     *
     * @return UTC 기준 시스템 Clock
     */
    @Bean
    @ConditionalOnMissingBean
    public Clock commonWebSystemClock() {
        return Clock.systemUTC();
    }

    /**
     * RFC 9457 ProblemDetail 응답 본문을 생성하는 팩토리 빈을 등록한다.
     *
     * @param clock 타임스탬프 필드 생성에 사용할 Clock
     * @return ProblemDetailFactory 빈
     */
    @Bean
    @ConditionalOnMissingBean
    public ProblemDetailFactory problemDetailFactory(final Clock clock) {
        return new ProblemDetailFactory(clock);
    }

    /**
     * Correlation ID 필터 빈을 등록한다.
     *
     * @return CorrelationIdFilter 빈
     */
    @Bean
    @ConditionalOnMissingBean
    public CorrelationIdFilter correlationIdFilter() {
        return new CorrelationIdFilter();
    }
}
