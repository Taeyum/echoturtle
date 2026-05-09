package kr.echoturtle.common.infra;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Import;

/**
 * {@link AsyncConfig} 를 자동 등록하는 Spring Boot auto-configuration.
 *
 * <p>{@code echoturtle.common.infra.async.enabled=false} 로 비활성화할 수 있다.
 * 기본값은 활성화({@code matchIfMissing = true})이다.</p>
 *
 * <p>이 auto-configuration 이 {@link AsyncConfig} 를 import 하므로
 * 각 서비스 애플리케이션에서 {@code @EnableAsync} 또는 {@link AsyncConfig} 를
 * 직접 선언할 필요가 없다.</p>
 *
 * @since 2026-05-10
 */
@AutoConfiguration
@ConditionalOnProperty(
        prefix = "echoturtle.common.infra.async",
        name = "enabled",
        havingValue = "true",
        matchIfMissing = true
)
@Import(AsyncConfig.class)
public class CommonInfraAsyncAutoConfiguration {
}
