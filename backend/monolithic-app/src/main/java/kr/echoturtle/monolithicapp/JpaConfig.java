package kr.echoturtle.monolithicapp;

import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

/**
 * JPA Auditing 설정.
 *
 * <p>BaseEntity의 {@code createdAt} / {@code updatedAt} 자동 채움을 활성화한다.
 * {@code @WebMvcTest} 슬라이스가 이 클래스를 제외하도록 메인 애플리케이션 클래스와 분리한다.</p>
 *
 * @since 2026-04-25
 */
@Configuration
@EnableJpaAuditing
public class JpaConfig {
}
