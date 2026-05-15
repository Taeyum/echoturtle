package kr.echoturtle.user.config;

import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

/**
 * JPA 엔티티·리포지토리 스캔 범위 설정.
 *
 * <p>{@code common-event} 의 {@link kr.echoturtle.common.event.CommonEventOutboxAutoConfiguration} 이
 * {@code echoturtle.event.outbox.enabled=true} 환경에서 자체적으로
 * {@code @EnableJpaRepositories(basePackageClasses = OutboxRepository.class)} 를 적용한다.
 * 이 자동 구성이 활성화되면 서비스의 기본 component scan 위치 대신 {@code common.event} 패키지로
 * JPA repository 스캔 범위가 축소되어, 본 서비스 소유 repository 인
 * {@link kr.echoturtle.user.infrastructure.persistence.UserRepository},
 * {@link kr.echoturtle.notification.infrastructure.persistence.NotificationRepository} 등이
 * 빈으로 등록되지 않는다. 이를 방지하기 위해 본 클래스에서 서비스 패키지의 entity / repository 스캔
 * 범위를 명시적으로 선언한다.</p>
 *
 * <p>{@code common-infra} 가 {@code spring-boot-starter-data-mongodb} 를 transitive 로 포함하기 때문에
 * Spring Data 가 strict repository configuration mode 로 동작하며, 본 설정의 명시 선언이
 * JPA store 식별의 기준이 된다.</p>
 *
 * <p><b>{@code common-event} 패키지 스캔 금지</b>: outbox 자동 구성이 동일 패키지를 자체 등록하므로,
 * 본 클래스에서 중복 명시하면 {@code outboxRepository} 빈이 두 번 등록되어
 * {@code BeanDefinitionOverrideException} 으로 컨텍스트 로드가 실패한다.</p>
 *
 * @since 2026-05-14
 */
@Configuration
@EntityScan(basePackages = {
        "kr.echoturtle.user.domain",
        "kr.echoturtle.notification.domain"
})
@EnableJpaRepositories(basePackages = {
        "kr.echoturtle.user.infrastructure.persistence",
        "kr.echoturtle.notification.infrastructure.persistence"
})
public class JpaScanConfig {
}
