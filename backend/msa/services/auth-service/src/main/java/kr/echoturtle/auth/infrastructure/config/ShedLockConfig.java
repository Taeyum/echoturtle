package kr.echoturtle.auth.infrastructure.config;

import javax.sql.DataSource;
import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.provider.jdbctemplate.JdbcTemplateLockProvider;
import net.javacrumbs.shedlock.spring.annotation.EnableSchedulerLock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * ShedLock 설정 — PollingOutboxRelay multi-pod 중복 발행 방어.
 *
 * <p>JDBC 기반 분산 락을 사용하여 동일 시점 복수의 pod 에서 Outbox 폴링이 실행되지 않도록 한다.</p>
 *
 * @since 2026-05-10
 */
@Configuration
@EnableSchedulerLock(defaultLockAtMostFor = "PT30S")
public class ShedLockConfig {

    /**
     * JDBC 기반 {@link LockProvider} 빈을 생성한다.
     *
     * <p>auth schema 의 shedlock 테이블을 사용한다 (V001 migration 으로 생성).</p>
     *
     * @param dataSource JPA 와 공유하는 DataSource
     * @return {@link JdbcTemplateLockProvider} 인스턴스
     */
    @Bean
    public LockProvider lockProvider(final DataSource dataSource) {
        return new JdbcTemplateLockProvider(
                JdbcTemplateLockProvider.Configuration.builder()
                        .withJdbcTemplate(new JdbcTemplate(dataSource))
                        .withTableName("auth.shedlock")
                        .usingDbTime()
                        .build()
        );
    }
}
