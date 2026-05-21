package kr.echoturtle.common.event;

import java.util.HashMap;
import java.util.Map;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.common.IsolationLevel;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.ContainerProperties;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

/**
 * Kafka 컨슈머 전용 설정.
 *
 * <p>MSA 서비스 전반에 적용되는 Kafka 신뢰성 컨슈머 설정을 제공한다.
 * {@code isolation.level=read_committed}로 uncommitted 메시지를 차단한다.</p>
 *
 * <p>이 설정은 {@link CommonEventKafkaConsumerAutoConfiguration}을 통해
 * {@code echoturtle.event.kafka.consumer.enabled=true} 프로퍼티로 활성화된다.
 * 직접 {@code @Import} 로 포함하거나 서비스의 {@code @Configuration} 으로 재선언할 수 있다.</p>
 *
 * <p>오류 처리 정책:
 * <ul>
 *   <li>retry: {@link FixedBackOff} interval=1000ms, maxAttempts=3 (최대 3회 재시도)</li>
 *   <li>DLT: 3회 모두 실패한 메시지는 {@link DeadLetterPublishingRecoverer} 가
 *       {@code <original-topic>.DLT} 토픽으로 발행한다 (Spring 기본 규칙).</li>
 *   <li>이 정책은 이 설정을 사용하는 모든 서비스의 consumer 에 적용된다.</li>
 * </ul>
 * </p>
 *
 * @since 2026-05-10
 */
@Configuration
public class KafkaConsumerConfig {

    @Value("${spring.kafka.bootstrap-servers}")
    private String bootstrapServers;

    @Value("${spring.kafka.consumer.group-id}")
    private String groupId;

    /**
     * Kafka 컨슈머 팩토리를 생성한다.
     *
     * <p>{@code isolation.level=read_committed}로 uncommitted 트랜잭션 메시지를 소비하지 않는다.
     * {@code auto.offset.reset=earliest}로 오프셋 누락 시 처음부터 재처리한다.
     * {@code enable.auto.commit=false}로 수동 커밋을 강제하여 메시지 손실을 방지한다.</p>
     *
     * @return 문자열 키/값 기반 {@link ConsumerFactory}
     */
    @Bean
    @ConditionalOnMissingBean
    public ConsumerFactory<String, String> kafkaConsumerFactory() {
        Map<String, Object> configs = new HashMap<>();
        configs.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, this.bootstrapServers);
        configs.put(ConsumerConfig.GROUP_ID_CONFIG, this.groupId);
        configs.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        configs.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        configs.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        configs.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, false);
        configs.put(ConsumerConfig.ISOLATION_LEVEL_CONFIG,
                IsolationLevel.READ_COMMITTED.toString().toLowerCase());
        configs.put(ConsumerConfig.MAX_POLL_RECORDS_CONFIG, 500);
        configs.put(ConsumerConfig.FETCH_MIN_BYTES_CONFIG, 1);
        configs.put(ConsumerConfig.FETCH_MAX_WAIT_MS_CONFIG, 500);
        return new DefaultKafkaConsumerFactory<>(configs);
    }

    /**
     * Kafka 리스너 컨테이너 팩토리를 생성한다.
     *
     * <p>AckMode를 {@code MANUAL_IMMEDIATE}로 설정하여 컨슈머가 명시적으로 오프셋을 커밋하도록 한다.
     * 동시성은 기본 1로 설정하며, 각 서비스에서 오버라이드 가능하다.</p>
     *
     * <p>오류 처리: {@link DefaultErrorHandler} + {@link FixedBackOff}(1000ms, 3회) 로 재시도한다.
     * 3회 모두 실패하면 {@link DeadLetterPublishingRecoverer} 가 {@code <original-topic>.DLT}
     * 토픽으로 발행하여 운영자가 수동 처리할 수 있도록 한다.</p>
     *
     * @param consumerFactory 컨슈머 팩토리
     * @param kafkaTemplate   DLT 발행에 사용할 KafkaTemplate (KafkaProducerConfig 빈)
     * @return {@link ConcurrentKafkaListenerContainerFactory} 인스턴스
     */
    @Bean
    @ConditionalOnMissingBean
    public ConcurrentKafkaListenerContainerFactory<String, String> kafkaListenerContainerFactory(
            ConsumerFactory<String, String> consumerFactory,
            KafkaTemplate<String, String> kafkaTemplate) {
        ConcurrentKafkaListenerContainerFactory<String, String> factory =
                new ConcurrentKafkaListenerContainerFactory<>();
        factory.setConsumerFactory(consumerFactory);
        factory.getContainerProperties().setAckMode(ContainerProperties.AckMode.MANUAL_IMMEDIATE);
        factory.setCommonErrorHandler(new DefaultErrorHandler(
                new DeadLetterPublishingRecoverer(kafkaTemplate),
                new FixedBackOff(1000L, 3L)
        ));
        return factory;
    }
}
