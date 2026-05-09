package kr.echoturtle.common.infra;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.context.annotation.Import;

import javax.sql.DataSource;

/**
 * {@link SchedulingConfig} 를 조건부로 자동 등록하는 Spring Boot auto-configuration.
 *
 * <p>다음 세 조건이 모두 충족될 때만 활성화된다.</p>
 * <ol>
 *   <li>ShedLock {@code shedlock-spring} 라이브러리가 classpath 에 존재한다.</li>
 *   <li>애플리케이션 컨텍스트에 {@link DataSource} 빈이 등록되어 있다.
 *       Mongo-only 서비스는 DataSource 빈이 없으므로 자동으로 제외된다.</li>
 *   <li>{@code echoturtle.common.infra.scheduling.enabled=true} 가 명시적으로 선언되어 있다
 *       (기본값 비활성화 — 스케줄러 사용 서비스만 opt-in).</li>
 * </ol>
 *
 * <p>활성화 시 각 서비스는 ShedLock 테이블을 직접 생성해야 한다.
 * 상세 DDL 은 {@link SchedulingConfig} JavaDoc 을 참조한다.</p>
 *
 * @since 2026-05-10
 */
@AutoConfiguration
@AutoConfigureAfter(DataSourceAutoConfiguration.class)
@ConditionalOnClass(name = "net.javacrumbs.shedlock.spring.annotation.SchedulerLock")
@ConditionalOnBean(DataSource.class)
@ConditionalOnProperty(
        prefix = "echoturtle.common.infra.scheduling",
        name = "enabled",
        havingValue = "true"
)
@Import(SchedulingConfig.class)
public class CommonInfraSchedulingAutoConfiguration {
}
