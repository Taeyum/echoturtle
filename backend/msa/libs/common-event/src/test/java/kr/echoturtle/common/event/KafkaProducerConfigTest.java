package kr.echoturtle.common.event;

import org.apache.kafka.clients.producer.ProducerConfig;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.assertj.AssertableApplicationContext;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.ProducerFactory;

import java.util.Map;

/**
 * {@link KafkaProducerConfig} property binding 단위 테스트.
 *
 * <p>prod 환경에서 hardcoded {@code snappy} 가 alpine musl libc 의 native lib 미호환으로
 * Pod CrashLoop 를 유발한 사고를 재발 방지하기 위해, compression-type 이 property 로
 * 외부 주입되는지 검증한다.</p>
 *
 * <p>검증 항목:
 * <ul>
 *   <li>property 미지정 시 기본값 {@code none}</li>
 *   <li>{@code echoturtle.event.kafka.producer.compression-type=lz4} 지정 시 그대로 전달</li>
 *   <li>{@code snappy} 명시 시 그대로 전달 (debian base 전환 후 재활성화 시나리오)</li>
 * </ul>
 *
 * @since 2026-05-19
 */
@DisplayName("KafkaProducerConfig 슬라이스 테스트")
class KafkaProducerConfigTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of())
            .withUserConfiguration(KafkaProducerConfig.class)
            .withPropertyValues("spring.kafka.bootstrap-servers=localhost:9092");

    @Nested
    @DisplayName("Happy: compression-type property binding")
    class HappyCase {

        @Test
        @DisplayName("property 미지정 — 기본값 none 이 producer configs 에 적용된다")
        void compressionType_default_none() {
            KafkaProducerConfigTest.this.contextRunner.run(context -> {
                final Map<String, Object> configs = extractProducerConfigs(context);
                Assertions.assertThat(configs.get(ProducerConfig.COMPRESSION_TYPE_CONFIG))
                        .isEqualTo("none");
            });
        }

        @Test
        @DisplayName("compression-type=lz4 지정 — producer configs 에 lz4 가 그대로 적용된다")
        void compressionType_override_lz4() {
            KafkaProducerConfigTest.this.contextRunner
                    .withPropertyValues("echoturtle.event.kafka.producer.compression-type=lz4")
                    .run(context -> {
                        final Map<String, Object> configs = extractProducerConfigs(context);
                        Assertions.assertThat(configs.get(ProducerConfig.COMPRESSION_TYPE_CONFIG))
                                .isEqualTo("lz4");
                    });
        }
    }

    @Nested
    @DisplayName("Edge: 운영 환경 재활성화 시나리오")
    class EdgeCase {

        @Test
        @DisplayName("compression-type=snappy 명시 — producer configs 에 snappy 가 그대로 적용된다")
        void compressionType_override_snappy() {
            KafkaProducerConfigTest.this.contextRunner
                    .withPropertyValues("echoturtle.event.kafka.producer.compression-type=snappy")
                    .run(context -> {
                        final Map<String, Object> configs = extractProducerConfigs(context);
                        Assertions.assertThat(configs.get(ProducerConfig.COMPRESSION_TYPE_CONFIG))
                                .isEqualTo("snappy");
                    });
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> extractProducerConfigs(final AssertableApplicationContext context) {
        final ProducerFactory<String, String> factory =
                (ProducerFactory<String, String>) context.getBean("kafkaProducerFactory");
        Assertions.assertThat(factory).isInstanceOf(DefaultKafkaProducerFactory.class);
        return ((DefaultKafkaProducerFactory<String, String>) factory).getConfigurationProperties();
    }
}
