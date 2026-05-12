package kr.echoturtle.engagement.config;

import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

/**
 * JPA 엔티티·리포지토리 스캔 범위 설정.
 *
 * <p>{@code @EntityScan} / {@code @EnableJpaRepositories} 를 {@code JpaConfig} (Auditing 전용)
 * 에서 분리한 별도 {@code @Configuration} 클래스로 둔다. 이렇게 분리하면
 * {@code @WebMvcTest} 슬라이스 테스트가 {@code TypeExcludeFilter} 로 본 클래스를 제외하여
 * JPA 관련 빈을 초기화하지 않으므로, {@code DataSource} 미존재 환경에서도 슬라이스 컨텍스트
 * 로드가 안전하다.</p>
 *
 * <p><b>{@code @ConditionalOnBean(DataSource.class)} 사용 금지</b>:
 * {@code @ConditionalOnBean} 은 사용자 {@code @Configuration} 클래스에서는 신뢰할 수 없다
 * (Spring Boot 공식 문서: "조건 매칭은 자동 구성 클래스에서만 안정적으로 사용 가능").
 * 사용자 {@code @Configuration} 은 자동 구성보다 먼저 처리되므로 {@link javax.sql.DataSource}
 * 빈이 아직 등록되지 않은 시점에 조건이 평가되어 본 설정이 비활성화되고
 * {@code BadgeRepository} 등 JPA 리포지토리 빈이 등록되지 않는 사고가 발생한다.</p>
 *
 * <p><b>{@code common-event} 패키지 스캔 금지</b>:
 * {@code common-event} 의 {@link kr.echoturtle.common.event.CommonEventOutboxAutoConfiguration} 이
 * {@code @EnableJpaRepositories(basePackageClasses = OutboxRepository.class)} 와
 * {@code @EntityScan(basePackageClasses = OutboxEntity.class)} 로 자체 등록한다. 본 클래스에서
 * 같은 패키지를 중복 명시하면 {@code outboxRepository} 빈이 두 번 등록되어
 * {@code BeanDefinitionOverrideException} 으로 컨텍스트 로드가 실패한다 (allow-override 비활성 시).
 * Outbox 비활성 환경에서는 자동 구성이 비활성화되며 {@code OutboxRepository} 가 미등록 상태로 남으나,
 * engagement-service 내부 코드가 {@link kr.echoturtle.common.event.OutboxRepository} 를 직접 참조하지
 * 않으므로 의존성 미해소 사고는 발생하지 않는다 (필요 시 {@code echoturtle.event.outbox.enabled=true}
 * 로 명시 활성화).</p>
 *
 * @since 2026-05-11
 */
@Configuration
@EntityScan(basePackages = "kr.echoturtle.engagement.domain")
@EnableJpaRepositories(basePackages = "kr.echoturtle.engagement.infrastructure.persistence")
public class JpaScanConfig {
}
