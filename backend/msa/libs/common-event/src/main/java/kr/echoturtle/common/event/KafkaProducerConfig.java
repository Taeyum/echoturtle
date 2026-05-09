package kr.echoturtle.common.event;

import java.util.HashMap;
import java.util.Map;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.StringSerializer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;

/**
 * Kafka 프로듀서 전용 설정.
 *
 * <p>MSA 서비스 전반에 적용되는 Kafka 신뢰성 프로듀서 설정을 제공한다.
 * {@code acks=all} + idempotent 모드로 메시지 유실을 방지한다.</p>
 *
 * <p>이 설정은 {@link CommonEventKafkaProducerAutoConfiguration}을 통해
 * {@code echoturtle.event.kafka.producer.enabled=true} 프로퍼티로 활성화된다.
 * 직접 {@code @Import} 로 포함하거나 서비스의 {@code @Configuration} 으로 재선언할 수 있다.</p>
 *
 * <p><b>at-least-once 보장</b>: 본 라이브러리는 at-least-once 발행만 보장한다.
 * Consumer 는 CloudEvent {@code id} 기반 idempotency 를 반드시 구현해야 한다.</p>
 *
 * @since 2026-05-10
 */
@Configuration
public class KafkaProducerConfig {

    @Value("${spring.kafka.bootstrap-servers}")
    private String bootstrapServers;

    /**
     * Kafka 프로듀서 팩토리를 생성한다.
     *
     * <p>{@code acks=all}, {@code enable.idempotence=true},
     * {@code retries=Integer.MAX_VALUE}, {@code max.in.flight.requests.per.connection=5}
     * 로 producer retry 중 broker-level 중복 가능성을 줄인다.</p>
     *
     * <p>이 설정은 DB transaction 과 Kafka 발행을 하나의 exactly-once 단위로 묶지 않는다.
     * Outbox 패턴은 본질적으로 at-least-once 이며, consumer 는 CloudEvent {@code id} 기반
     * idempotency 를 보유해야 한다.</p>
     *
     * @return 문자열 키/값 기반 {@link ProducerFactory}
     */
    @Bean
    @ConditionalOnMissingBean
    public ProducerFactory<String, String> kafkaProducerFactory() {
        Map<String, Object> configs = new HashMap<>();
        configs.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, this.bootstrapServers);
        configs.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        configs.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        configs.put(ProducerConfig.ACKS_CONFIG, "all");
        configs.put(ProducerConfig.ENABLE_IDEMPOTENCE_CONFIG, true);
        configs.put(ProducerConfig.RETRIES_CONFIG, Integer.MAX_VALUE);
        configs.put(ProducerConfig.MAX_IN_FLIGHT_REQUESTS_PER_CONNECTION, 5);
        configs.put(ProducerConfig.COMPRESSION_TYPE_CONFIG, "snappy");
        configs.put(ProducerConfig.LINGER_MS_CONFIG, 5);
        configs.put(ProducerConfig.BATCH_SIZE_CONFIG, 32 * 1024);
        return new DefaultKafkaProducerFactory<>(configs);
    }

    /**
     * Kafka 메시지 발행을 위한 {@link KafkaTemplate}을 생성한다.
     *
     * @param factory 프로듀서 팩토리
     * @return 문자열 키/값 기반 {@link KafkaTemplate}
     */
    @Bean
    @ConditionalOnMissingBean
    public KafkaTemplate<String, String> kafkaTemplate(ProducerFactory<String, String> factory) {
        return new KafkaTemplate<>(factory);
    }
}
