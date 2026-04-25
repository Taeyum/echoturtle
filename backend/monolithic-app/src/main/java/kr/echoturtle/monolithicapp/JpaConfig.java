package kr.echoturtle.monolithicapp;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.auditing.DateTimeProvider;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

import java.time.OffsetDateTime;
import java.util.Optional;

/**
 * JPA Auditing 설정.
 *
 * <p>BaseEntity의 {@code createdAt} / {@code updatedAt} 자동 채움을 활성화한다.
 * {@code @WebMvcTest} 슬라이스가 이 클래스를 제외하도록 메인 애플리케이션 클래스와 분리한다.</p>
 *
 * <p>{@code offsetDateTimeProvider} Bean을 통해 {@link OffsetDateTime} 타입 감사 필드를
 * H2 / PostgreSQL 모두에서 올바르게 처리한다.</p>
 *
 * @since 2026-04-25
 */
@Configuration
@EnableJpaAuditing(dateTimeProviderRef = "offsetDateTimeProvider")
public class JpaConfig {

    /**
     * JPA Auditing 에서 {@link OffsetDateTime} 타입 필드에 현재 시각을 주입하는 {@link DateTimeProvider}.
     *
     * <p>기본 {@code DateTimeProvider}는 {@code LocalDateTime}을 반환하므로
     * {@code OffsetDateTime} 필드에 적용 시 변환 오류가 발생한다. 이를 방지하기 위해
     * {@code OffsetDateTime.now()}를 반환하는 커스텀 provider를 등록한다.</p>
     *
     * @return OffsetDateTime.now(UTC) 를 반환하는 DateTimeProvider
     */
    @Bean
    public DateTimeProvider offsetDateTimeProvider() {
        return () -> Optional.of(OffsetDateTime.now());
    }
}
