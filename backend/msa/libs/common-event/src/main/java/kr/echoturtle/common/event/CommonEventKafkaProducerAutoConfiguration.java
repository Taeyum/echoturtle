package kr.echoturtle.common.event;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.core.KafkaTemplate;

/**
 * Kafka 프로듀서 auto-configuration.
 *
 * <p>{@code echoturtle.event.kafka.producer.enabled=true} 프로퍼티를 명시한 서비스에서만
 * {@link KafkaProducerConfig}를 등록한다. 기본값은 비활성화(false)로 opt-in 방식이다.</p>
 *
 * <p>서비스의 {@code application.yml} 에서 다음과 같이 활성화한다.
 * <pre>{@code
 * echoturtle:
 *   event:
 *     kafka:
 *       producer:
 *         enabled: true
 * }</pre>
 * </p>
 *
 * @since 2026-05-10
 */
@AutoConfiguration
@ConditionalOnClass(KafkaTemplate.class)
@ConditionalOnProperty(
        prefix = "echoturtle.event.kafka.producer",
        name = "enabled",
        havingValue = "true"
)
@Import(KafkaProducerConfig.class)
public class CommonEventKafkaProducerAutoConfiguration {
}
