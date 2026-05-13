package kr.echoturtle.chatmedia.config;

import kr.echoturtle.chatmedia.infrastructure.persistence.ProcessedEventEntity;
import kr.echoturtle.chatmedia.infrastructure.persistence.ProcessedEventRepository;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

/**
 * chat-media-service JPA 엔티티·리포지토리 스캔 범위 설정.
 *
 * <p>MongoDB repository 와 JPA repository 를 함께 사용하는 서비스라 JPA scan 범위를 명시한다.
 * common-event 의 outbox repository 는 common-event auto-configuration 이 별도로 등록하므로
 * 이 설정에서는 chat-media-service 소유 JPA repository 만 스캔한다.</p>
 *
 * @since 2026-05-13
 */
@Configuration
@EntityScan(basePackageClasses = ProcessedEventEntity.class)
@EnableJpaRepositories(basePackageClasses = ProcessedEventRepository.class)
public class JpaScanConfig {
}
