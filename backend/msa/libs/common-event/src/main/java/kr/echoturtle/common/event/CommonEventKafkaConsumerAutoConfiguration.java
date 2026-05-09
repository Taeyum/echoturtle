package kr.echoturtle.common.event;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.annotation.KafkaListener;

/**
 * Kafka 컨슈머 auto-configuration.
 *
 * <p>{@code echoturtle.event.kafka.consumer.enabled=true} 프로퍼티를 명시한 서비스에서만
 * {@link KafkaConsumerConfig}를 등록한다. 기본값은 비활성화(false)로 opt-in 방식이다.</p>
 *
 * <p>서비스의 {@code application.yml} 에서 다음과 같이 활성화한다.
 * <pre>{@code
 * echoturtle:
 *   event:
 *     kafka:
 *       consumer:
 *         enabled: true
 * spring:
 *   kafka:
 *     consumer:
 *       group-id: my-service-group
 * }</pre>
 * </p>
 *
 * @since 2026-05-10
 */
@AutoConfiguration
@ConditionalOnClass(KafkaListener.class)
@ConditionalOnProperty(
        prefix = "echoturtle.event.kafka.consumer",
        name = "enabled",
        havingValue = "true"
)
@Import(KafkaConsumerConfig.class)
public class CommonEventKafkaConsumerAutoConfiguration {
}
