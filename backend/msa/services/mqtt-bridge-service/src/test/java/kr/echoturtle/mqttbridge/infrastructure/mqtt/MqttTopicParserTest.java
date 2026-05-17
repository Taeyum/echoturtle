package kr.echoturtle.mqttbridge.infrastructure.mqtt;

import kr.echoturtle.mqttbridge.domain.IotDeviceType;
import kr.echoturtle.mqttbridge.domain.IotTopicChannel;
import kr.echoturtle.mqttbridge.domain.TopicParseResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link MqttTopicParser} 단위 테스트.
 *
 * @since 2026-05-17
 */
@DisplayName("MqttTopicParser")
class MqttTopicParserTest {

    private MqttTopicParser sut;

    @BeforeEach
    void setUp() {
        this.sut = new MqttTopicParser();
    }

    @Nested
    @DisplayName("[Happy] 유효한 4-tier 토픽 파싱")
    class ValidTopics {

        @Test
        @DisplayName("eco-turtle/robots/{id}/events 를 ROBOTS + EVENTS 로 파싱한다")
        void parsesRobotEventsTopic() {
            // Given / When
            TopicParseResult result = sut.parse("eco-turtle/robots/turtle_001/events");

            // Then
            assertThat(result).isInstanceOf(TopicParseResult.Success.class);
            TopicParseResult.Success success = (TopicParseResult.Success) result;
            assertThat(success.topic().deviceType()).isEqualTo(IotDeviceType.ROBOTS);
            assertThat(success.topic().deviceId()).isEqualTo("turtle_001");
            assertThat(success.topic().channel()).isEqualTo(IotTopicChannel.EVENTS);
        }

        @Test
        @DisplayName("eco-turtle/robots/{id}/status 를 ROBOTS + STATUS 로 파싱한다")
        void parsesRobotStatusTopic() {
            // Given / When
            TopicParseResult result = sut.parse("eco-turtle/robots/TURTLE-001/status");

            // Then
            assertThat(result).isInstanceOf(TopicParseResult.Success.class);
            TopicParseResult.Success success = (TopicParseResult.Success) result;
            assertThat(success.topic().deviceType()).isEqualTo(IotDeviceType.ROBOTS);
            assertThat(success.topic().channel()).isEqualTo(IotTopicChannel.STATUS);
        }

        @Test
        @DisplayName("eco-turtle/robots/{id}/errors 를 ROBOTS + ERRORS 로 파싱한다")
        void parsesRobotErrorsTopic() {
            // Given / When
            TopicParseResult result = sut.parse("eco-turtle/robots/turtle_small_001/errors");

            // Then
            assertThat(result).isInstanceOf(TopicParseResult.Success.class);
            TopicParseResult.Success success = (TopicParseResult.Success) result;
            assertThat(success.topic().channel()).isEqualTo(IotTopicChannel.ERRORS);
        }

        @Test
        @DisplayName("eco-turtle/bins/{id}/status 를 BINS + STATUS 로 파싱한다")
        void parsesBinStatusTopic() {
            // Given / When
            TopicParseResult result = sut.parse("eco-turtle/bins/bin_001/status");

            // Then
            assertThat(result).isInstanceOf(TopicParseResult.Success.class);
            TopicParseResult.Success success = (TopicParseResult.Success) result;
            assertThat(success.topic().deviceType()).isEqualTo(IotDeviceType.BINS);
            assertThat(success.topic().deviceId()).isEqualTo("bin_001");
            assertThat(success.topic().channel()).isEqualTo(IotTopicChannel.STATUS);
        }

        @Test
        @DisplayName("eco-turtle/bins/{id}/events 를 BINS + EVENTS 로 파싱한다")
        void parsesBinEventsTopic() {
            // Given / When
            TopicParseResult result = sut.parse("eco-turtle/bins/bin_002/events");

            // Then
            assertThat(result).isInstanceOf(TopicParseResult.Success.class);
            TopicParseResult.Success success = (TopicParseResult.Success) result;
            assertThat(success.topic().deviceType()).isEqualTo(IotDeviceType.BINS);
            assertThat(success.topic().channel()).isEqualTo(IotTopicChannel.EVENTS);
        }

        @Test
        @DisplayName("deviceId 에 하이픈이 포함된 경우도 그대로 반환한다")
        void parsesDeviceIdWithHyphen() {
            // Given / When
            TopicParseResult result = sut.parse("eco-turtle/robots/TURTLE-small-001/events");

            // Then
            assertThat(result).isInstanceOf(TopicParseResult.Success.class);
            assertThat(((TopicParseResult.Success) result).topic().deviceId()).isEqualTo("TURTLE-small-001");
        }
    }

    @Nested
    @DisplayName("[Edge] 경계 케이스")
    class EdgeCases {

        @Test
        @DisplayName("device_type segment 가 대문자인 경우 대소문자 무시하여 파싱한다")
        void parsesUpperCaseDeviceType() {
            // Given / When
            TopicParseResult result = sut.parse("eco-turtle/ROBOTS/turtle_001/status");

            // Then
            assertThat(result).isInstanceOf(TopicParseResult.Success.class);
            assertThat(((TopicParseResult.Success) result).topic().deviceType()).isEqualTo(IotDeviceType.ROBOTS);
        }

        @Test
        @DisplayName("channel segment 가 대문자인 경우 대소문자 무시하여 파싱한다")
        void parsesUpperCaseChannel() {
            // Given / When
            TopicParseResult result = sut.parse("eco-turtle/robots/turtle_001/EVENTS");

            // Then
            assertThat(result).isInstanceOf(TopicParseResult.Success.class);
            assertThat(((TopicParseResult.Success) result).topic().channel()).isEqualTo(IotTopicChannel.EVENTS);
        }
    }

    @Nested
    @DisplayName("[Negative] 4-tier 계약 위반")
    class InvalidTopics {

        @Test
        @DisplayName("null 토픽은 Failure(topic-blank) 를 반환한다")
        void returnsFailureForNullTopic() {
            // Given / When
            TopicParseResult result = sut.parse(null);

            // Then
            assertThat(result).isInstanceOf(TopicParseResult.Failure.class);
            assertThat(((TopicParseResult.Failure) result).reason()).isEqualTo("topic-blank");
        }

        @Test
        @DisplayName("빈 토픽은 Failure(topic-blank) 를 반환한다")
        void returnsFailureForBlankTopic() {
            // Given / When
            TopicParseResult result = sut.parse("   ");

            // Then
            assertThat(result).isInstanceOf(TopicParseResult.Failure.class);
            assertThat(((TopicParseResult.Failure) result).reason()).isEqualTo("topic-blank");
        }

        @ParameterizedTest
        @DisplayName("tier 수가 4가 아닌 경우 Failure(tier-count-not-4) 를 반환한다")
        @ValueSource(strings = {
                "eco-turtle/robots/turtle_001",
                "eco-turtle/robots",
                "eco-turtle/robots/turtle_001/events/extra"
        })
        void returnsFailureForWrongTierCount(final String topic) {
            // Given / When
            TopicParseResult result = sut.parse(topic);

            // Then
            assertThat(result).isInstanceOf(TopicParseResult.Failure.class);
            assertThat(((TopicParseResult.Failure) result).reason()).isEqualTo("tier-count-not-4");
        }

        @Test
        @DisplayName("root segment 가 eco-turtle 이 아닌 경우 Failure(root-not-eco-turtle) 를 반환한다")
        void returnsFailureForWrongRoot() {
            // Given / When
            TopicParseResult result = sut.parse("turtle/robots/turtle_001/events");

            // Then
            assertThat(result).isInstanceOf(TopicParseResult.Failure.class);
            assertThat(((TopicParseResult.Failure) result).reason()).isEqualTo("root-not-eco-turtle");
        }

        @Test
        @DisplayName("미지원 device_type 은 Failure(unknown-device-type) 를 반환한다")
        void returnsFailureForUnknownDeviceType() {
            // Given / When
            TopicParseResult result = sut.parse("eco-turtle/sensors/sensor_001/events");

            // Then
            assertThat(result).isInstanceOf(TopicParseResult.Failure.class);
            assertThat(((TopicParseResult.Failure) result).reason()).isEqualTo("unknown-device-type");
        }

        @Test
        @DisplayName("미지원 channel 은 Failure(unknown-channel) 를 반환한다")
        void returnsFailureForUnknownChannel() {
            // Given / When
            TopicParseResult result = sut.parse("eco-turtle/robots/turtle_001/telemetry");

            // Then
            assertThat(result).isInstanceOf(TopicParseResult.Failure.class);
            assertThat(((TopicParseResult.Failure) result).reason()).isEqualTo("unknown-channel");
        }
    }
}
