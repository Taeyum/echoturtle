package kr.echoturtle.common.domain;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;

/**
 * common-domain 모듈의 Spring Boot auto-configuration.
 *
 * <p>{@code echoturtle.common.domain.enabled=true} (기본값 true) 일 때 활성화된다.
 * 각 MSA 서비스가 본 모듈을 의존하면 별도 component scan 설정 없이 자동 등록된다.</p>
 *
 * @since 2026-05-10
 */
@AutoConfiguration
@ConditionalOnProperty(
        prefix = "echoturtle.common.domain",
        name = "enabled",
        havingValue = "true",
        matchIfMissing = true)
public class CommonDomainAutoConfiguration {

    /**
     * UUIDv7 발급기 Bean을 등록한다.
     *
     * <p>동일 타입의 Bean이 이미 등록되어 있으면 본 Bean 등록을 건너뛴다.</p>
     *
     * @return {@link UuidV7Generator} singleton Bean
     */
    @Bean
    @ConditionalOnMissingBean
    public UuidV7Generator uuidV7Generator() {
        return new UuidV7Generator();
    }
}
