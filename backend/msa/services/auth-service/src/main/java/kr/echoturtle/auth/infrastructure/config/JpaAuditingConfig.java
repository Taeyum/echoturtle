package kr.echoturtle.auth.infrastructure.config;

import java.time.OffsetDateTime;
import java.util.Optional;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.auditing.DateTimeProvider;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

/**
 * JPA Auditing 설정 — {@code created_at} / {@code updated_at} 자동 관리.
 *
 * <p>{@link DateTimeProvider} 를 {@link OffsetDateTime} 기반으로 등록하여
 * {@link kr.echoturtle.common.domain.BaseEntity} 의 {@code OffsetDateTime} 필드와 타입을 정합시킨다.
 * Spring Data JPA 기본 타입인 {@code LocalDateTime} 으로는 {@code OffsetDateTime} 컬럼 변환이 불가하다.</p>
 *
 * @since 2026-05-10
 */
@Configuration
@EnableJpaAuditing(dateTimeProviderRef = "offsetDateTimeProvider")
public class JpaAuditingConfig {

    /**
     * {@link OffsetDateTime} 기반 {@link DateTimeProvider} 빈을 생성한다.
     *
     * @return 현재 시각을 {@link OffsetDateTime} 으로 반환하는 provider
     */
    @Bean
    public DateTimeProvider offsetDateTimeProvider() {
        return () -> Optional.of(OffsetDateTime.now());
    }
}
