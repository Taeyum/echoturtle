package kr.echoturtle.engagement.config;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Optional;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.auditing.DateTimeProvider;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

/**
 * JPA 설정 — 생성/수정 시각 자동 관리 활성화.
 *
 * <p>{@code @EnableJpaAuditing}을 메인 클래스와 분리하여 {@code @DataJpaTest} 슬라이스 테스트에서
 * 빈 충돌 없이 단독 import 가 가능하도록 설계한다.</p>
 *
 * <p>{@link DateTimeProvider} 빈을 등록하여 JPA Auditing 이 {@link OffsetDateTime} 타입을
 * 정상 처리하도록 한다.</p>
 *
 * <p>{@code @EntityScan} / {@code @EnableJpaRepositories} 는 {@link JpaScanConfig} 에서
 * engagement 도메인·persistence 패키지로 한정 선언한다. {@code common-event} 의
 * {@code CommonEventOutboxAutoConfiguration} 이 자체 {@code @EnableJpaRepositories} 로
 * {@code OutboxRepository} 를 등록하므로, 본 서비스는 {@code common-event} 패키지를 중복 스캔하지 않는다
 * (중복 스캔 시 {@code BeanDefinitionOverrideException}).</p>
 *
 * @since 2026-05-11
 */
@Configuration
@EnableJpaAuditing(dateTimeProviderRef = "auditingDateTimeProvider")
public class JpaConfig {

    /**
     * JPA Auditing 에서 사용할 {@link DateTimeProvider}를 등록한다.
     *
     * <p>{@link OffsetDateTime}을 반환하여 {@link kr.echoturtle.common.domain.BaseEntity}의
     * {@code created_at}/{@code updated_at} 필드와 타입을 일치시킨다.</p>
     *
     * @return {@link OffsetDateTime} 기반 DateTimeProvider
     */
    @Bean
    public DateTimeProvider auditingDateTimeProvider() {
        return () -> Optional.of(OffsetDateTime.now());
    }

    /**
     * UTC 기준 시스템 Clock 빈을 등록한다.
     *
     * <p>SSE ticket 만료 시각 계산 등 시간 의존 로직에서 테스트 가능한 Clock 주입을 제공한다.</p>
     *
     * @return UTC 시스템 Clock
     */
    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
