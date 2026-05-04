package kr.echoturtle.monolithicapp.auth.application;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/**
 * 테스트 JWT 발급 기능 설정.
 *
 * @since 2026-05-04
 */
@Profile("dev & test-auth")
@ConditionalOnProperty(prefix = "app.test.auth", name = "enabled", havingValue = "true")
@Configuration
@EnableConfigurationProperties(TestAuthProperties.class)
public class TestAuthConfiguration {
}
