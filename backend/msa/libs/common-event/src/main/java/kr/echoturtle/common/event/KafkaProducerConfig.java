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
 * <p><b>compression-type</b>: {@code echoturtle.event.kafka.producer.compression-type}
 * 프로퍼티로 producer 압축 알고리즘을 지정한다(기본값 {@code none}). {@code snappy}/{@code lz4}/
 * {@code zstd} 등 native lib 의존 알고리즘은 컨테이너 런타임이 해당 native dependency 를
 * 제공할 때만 사용한다. alpine musl libc 환경에서는 {@code none} 으로 두는 것이 안전하다.</p>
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

    @Value("${echoturtle.event.kafka.producer.compression-type:none}")
    private String compressionType;

    /**
     * Kafka 프로듀서 팩토리를 생성한다.
     *
     * <p>{@code acks=all}, {@code enable.idempotence=true},
     * {@code retries=Integer.MAX_VALUE}, {@code max.in.flight.requests.per.connection=5}
     * 로 producer retry 중 broker-level 중복 가능성을 줄인다.</p>
     *
     * <p>{@code compression.type} 은 {@code echoturtle.event.kafka.producer.compression-type}
     * 프로퍼티 값으로 주입되며, 기본값은 {@code none} 이다. native lib 의존 알고리즘
     * ({@code snappy}/{@code lz4}/{@code zstd}) 은 runtime 환경의 호환성을 사전 검증해야 한다.</p>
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
        configs.put(ProducerConfig.COMPRESSION_TYPE_CONFIG, this.compressionType);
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
