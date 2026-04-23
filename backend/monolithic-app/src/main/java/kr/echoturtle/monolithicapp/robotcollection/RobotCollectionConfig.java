package kr.echoturtle.monolithicapp.robotcollection;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

import java.time.Clock;

/**
 * 수거 도메인 공통 설정 클래스.
 *
 * <p>{@link Clock} Bean을 {@code @Primary}로 단일 등록한다.
 * 향후 다른 도메인이 동일하게 등록할 경우 {@code @Qualifier}로 구분 필요.</p>
 *
 * @since 2026-04-23
 */
@Configuration
public class RobotCollectionConfig {

    /**
     * UTC 기준 시스템 시계 Bean을 등록한다.
     *
     * <p>{@code Clock.systemUTC()}를 사용하여 JVM 타임존 설정에 독립적인 UTC 시각을 보장한다.
     * {@code @Primary}로 단일 후보를 지정하여 여러 {@link Clock} Bean 등록 시 발생하는
     * {@code NoUniqueBeanDefinitionException} 충돌을 방지한다.</p>
     *
     * @return UTC 기준 시스템 시계
     * @since 2026-04-23
     */
    @Bean
    @Primary
    public Clock clock() {
        return Clock.systemUTC();
    }
}
