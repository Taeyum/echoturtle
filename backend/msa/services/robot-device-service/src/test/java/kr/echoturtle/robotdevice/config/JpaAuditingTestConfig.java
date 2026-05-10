package kr.echoturtle.robotdevice.config;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

/**
 * JPA Auditing 활성화 테스트 설정.
 *
 * <p>{@code @DataJpaTest} 슬라이스 테스트 환경에서 {@code @EnableJpaAuditing}을 활성화한다.
 * {@code created_at}/{@code updated_at} 자동 관리를 위해 필요하다.</p>
 *
 * @since 2026-05-10
 */
@TestConfiguration
@EnableJpaAuditing
public class JpaAuditingTestConfig {
}
