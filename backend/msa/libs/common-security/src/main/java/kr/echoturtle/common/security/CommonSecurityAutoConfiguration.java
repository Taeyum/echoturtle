package kr.echoturtle.common.security;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;

/**
 * common-security 모듈의 Spring Boot auto-configuration.
 *
 * <p>본 모듈의 빈은 모두 명시적 opt-in 방식으로 동작한다.
 * 각 서비스가 property를 통해 명시적으로 활성화해야 빈이 등록된다.
 * 신뢰 헤더 strip 필터는 gateway가 발급한 trusted header까지 backend에서 제거하는
 * 위험이 있어 기본값은 비활성화이며, 명시적 opt-in만 허용한다.</p>
 *
 * @since 2026-05-10
 */
@AutoConfiguration
public class CommonSecurityAutoConfiguration {

    /**
     * 외부 요청의 위조 trusted header를 제거하는 필터를 등록한다.
     *
     * <p>명시적 opt-in이 필요하다 ({@code echoturtle.security.trusted-header-stripping.enabled=true}).
     * gateway가 발급한 trusted header가 backend까지 도달하는 토폴로지에서는 비활성화를 권장한다.</p>
     *
     * @return {@link TrustedHeaderStrippingFilter} 빈
     */
    @Bean
    @Order(Ordered.HIGHEST_PRECEDENCE)
    @ConditionalOnMissingBean
    @ConditionalOnProperty(
            prefix = "echoturtle.security.trusted-header-stripping",
            name = "enabled",
            havingValue = "true"
    )
    public TrustedHeaderStrippingFilter trustedHeaderStrippingFilter() {
        return new TrustedHeaderStrippingFilter();
    }
}
