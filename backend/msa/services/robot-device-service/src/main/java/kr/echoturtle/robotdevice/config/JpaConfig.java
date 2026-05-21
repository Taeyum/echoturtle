package kr.echoturtle.robotdevice.config;

import java.time.OffsetDateTime;
import java.util.Optional;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.auditing.DateTimeProvider;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

/**
 * JPA 설정 — {@link org.springframework.data.annotation.CreatedDate},
 * {@link org.springframework.data.annotation.LastModifiedDate} 자동 관리 활성화.
 *
 * <p>{@code @EnableJpaAuditing}을 메인 클래스와 분리하여 {@code @DataJpaTest} 슬라이스 테스트에서
 * 빈 충돌 없이 단독 import가 가능하도록 설계한다.</p>
 *
 * <p>{@link DateTimeProvider} 빈을 등록하여 JPA Auditing이 {@link OffsetDateTime} 타입을
 * 정상 처리하도록 한다.</p>
 *
 * @since 2026-05-10
 */
@Configuration
@EnableJpaAuditing(dateTimeProviderRef = "auditingDateTimeProvider")
public class JpaConfig {

    /**
     * JPA Auditing 에서 사용할 {@link DateTimeProvider}를 등록한다.
     *
     * <p>{@link OffsetDateTime}을 반환하여 {@link kr.echoturtle.common.domain.BaseEntity}의
     * {@code created_at}/{@code updated_at} 필드와 타입을 일치시킨다.</p>
     *
     * @return {@link OffsetDateTime} 기반 DateTimeProvider
     */
    @Bean
    public DateTimeProvider auditingDateTimeProvider() {
        return () -> Optional.of(OffsetDateTime.now());
    }
}
