package kr.echoturtle.chatmedia.config;

import kr.echoturtle.chatmedia.infrastructure.persistence.ProcessedEventEntity;
import kr.echoturtle.chatmedia.infrastructure.persistence.ProcessedEventRepository;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.FilterType;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.data.mongodb.repository.MongoRepository;

/**
 * chat-media-service JPA 엔티티·리포지토리 스캔 범위 설정.
 *
 * <p>MongoDB repository 와 JPA repository 를 함께 사용하는 서비스에서 두 store 의 스캔이
 * 간섭하지 않도록 JPA scan 범위를 패키지 단위로 명시한다.</p>
 *
 * <p>chat-media 는 {@code kr.echoturtle.chatmedia.infrastructure.persistence} 패키지 안에
 * {@link MongoRepository} 를 extend 하는 {@code ChatMessageRepository}, {@code PhotoRepository},
 * {@code TrashPhotoRepository} 와 {@code JpaRepository} 를 extend 하는
 * {@code ProcessedEventRepository} 가 공존한다.
 * {@code @EnableJpaRepositories} 스캔 범위에 Mongo repository 패키지가 포함되면
 * JPA repository factory 가 Mongo repository 인터페이스를 처리하려 시도하고,
 * {@code MongoTemplate} 빈을 먼저 요구하면서 context refresh 가 실패한다.
 * 이를 방지하기 위해 {@code @EnableJpaRepositories} 에
 * {@link MongoRepository} 를 extend 하는 인터페이스를 {@code excludeFilters} 로 제외한다.</p>
 *
 * <p>{@code common-event} 의 {@link kr.echoturtle.common.event.OutboxRepository} 는
 * {@link kr.echoturtle.common.event.CommonEventOutboxAutoConfiguration} 이 별도 등록하므로
 * 본 설정에서 중복 선언하지 않는다.
 * (중복 선언 시 {@code BeanDefinitionOverrideException} 위험 — robot-collection JpaScanConfig
 * 주석 참고)</p>
 *
 * @since 2026-05-13
 */
@Configuration
@EntityScan(basePackageClasses = ProcessedEventEntity.class)
@EnableJpaRepositories(
        basePackageClasses = ProcessedEventRepository.class,
        excludeFilters = @ComponentScan.Filter(
                type = FilterType.ASSIGNABLE_TYPE,
                classes = MongoRepository.class
        )
)
public class JpaScanConfig {
}
