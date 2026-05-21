package kr.echoturtle.common.infra;

import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.provider.jdbctemplate.JdbcTemplateLockProvider;
import net.javacrumbs.shedlock.spring.annotation.EnableSchedulerLock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;

/**
 * 스케줄러 분산락 설정을 등록한다.
 *
 * <p>k3s 멀티 파드 환경에서 {@code @Scheduled} cron이 단일 파드에서만 실행되도록
 * ShedLock {@link LockProvider}를 구성한다.
 * {@code @EnableScheduling}은 각 애플리케이션 진입점에 선언되어 있으므로 중복 선언하지 않는다.</p>
 *
 * <p>{@code defaultLockAtMostFor = "PT2M"}: 개별 {@code @SchedulerLock}에서 재정의 가능한
 * 락 최대 유지 시간 상한. 파드가 비정상 종료된 경우 2분 후 자동 해제된다.</p>
 *
 * <p>{@code usingDbTime()}: PostgreSQL의 {@code NOW()}를 기준 시각으로 사용하여
 * 파드 간 클럭 스큐(clock skew) 영향을 제거한다.</p>
 *
 * <p><b>마이그레이션 책임</b>: 이 설정을 활성화하는 서비스는 아래 ShedLock 테이블을
 * 직접 생성해야 한다. Flyway 위치 권장: {@code db/migration/V{NNN}__shedlock_table.sql}.</p>
 * <pre>{@code
 * CREATE TABLE shedlock (
 *   name       VARCHAR(64)  NOT NULL,
 *   lock_until TIMESTAMP    NOT NULL,
 *   locked_at  TIMESTAMP    NOT NULL,
 *   locked_by  VARCHAR(255) NOT NULL,
 *   PRIMARY KEY (name)
 * );
 * }</pre>
 *
 * @since 2026-05-03
 */
@Configuration
@EnableSchedulerLock(defaultLockAtMostFor = "PT2M")
public class SchedulingConfig {

    /**
     * ShedLock JDBC 기반 락 제공자를 등록한다.
     *
     * @param dataSource 애플리케이션 공유 DataSource
     * @return {@link JdbcTemplateLockProvider} 인스턴스
     */
    @Bean
    public LockProvider lockProvider(final DataSource dataSource) {
        return new JdbcTemplateLockProvider(
                JdbcTemplateLockProvider.Configuration.builder()
                        .withJdbcTemplate(new JdbcTemplate(dataSource))
                        .usingDbTime()
                        .build()
        );
    }
}
