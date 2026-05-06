package kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.parser;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * MqttTopicParser 단위 테스트.
 *
 * <p>Happy 4 + Negative/Edge 4+ 케이스로 5조건 완전 검증.</p>
 */
@DisplayName("MqttTopicParser")
class MqttTopicParserTest {

    private MqttTopicParser parser;

    @BeforeEach
    void setUp() {
        this.parser = new MqttTopicParser();
    }

    // -------------------------------------------------------------------------
    // Happy Path
    // -------------------------------------------------------------------------

    @Nested
    @DisplayName("정상 파싱")
    class HappyPath {

        @Test
        @DisplayName("sensor topic 을 올바르게 파싱한다")
        void parse_sensorTopic_returnsParsedResult() {
            // given
            final String topic = "turtle/robot-rt-001/sensor/in";

            // when
            final ParsedIotTopic result = parser.parse(topic);

            // then
            assertThat(result.deviceId()).isEqualTo("robot-rt-001");
            assertThat(result.purpose()).isEqualTo(IotTopicPurpose.SENSOR);
            assertThat(result.direction()).isEqualTo("in");
        }

        @Test
        @DisplayName("pose topic 을 올바르게 파싱한다")
        void parse_poseTopic_returnsParsedResult() {
            // when
            final ParsedIotTopic result = parser.parse("turtle/mari/pose/in");

            // then
            assertThat(result.deviceId()).isEqualTo("mari");
            assertThat(result.purpose()).isEqualTo(IotTopicPurpose.POSE);
        }

        @Test
        @DisplayName("status topic 을 올바르게 파싱한다")
        void parse_statusTopic_returnsParsedResult() {
            // when
            final ParsedIotTopic result = parser.parse("turtle/t-01/status/in");

            // then
            assertThat(result.purpose()).isEqualTo(IotTopicPurpose.STATUS);
        }

        @Test
        @DisplayName("ack topic 을 올바르게 파싱한다")
        void parse_ackTopic_returnsParsedResult() {
            // when
            final ParsedIotTopic result = parser.parse("turtle/dev-jetson/ack/in");

            // then
            assertThat(result.deviceId()).isEqualTo("dev-jetson");
            assertThat(result.purpose()).isEqualTo(IotTopicPurpose.ACK);
        }
    }

    // -------------------------------------------------------------------------
    // Negative / Edge
    // -------------------------------------------------------------------------

    @Nested
    @DisplayName("tier 수 위반")
    class TierCountViolation {

        @ParameterizedTest
        @DisplayName("segment 가 4가 아닌 topic 은 예외를 던진다")
        @ValueSource(strings = {
                "turtle/robot-001/sensor",           // 3-tier
                "turtle/robot-001/sensor/in/extra",  // 5-tier
                "turtle"                             // 1-tier
        })
        void parse_wrongTierCount_throwsException(final String topic) {
            assertThatThrownBy(() -> parser.parse(topic))
                    .isInstanceOf(UnsupportedMqttTopicException.class);
        }
    }

    @Nested
    @DisplayName("root 위반")
    class RootViolation {

        @Test
        @DisplayName("root 가 turtle 이 아니면 예외를 던진다")
        void parse_wrongRoot_throwsException() {
            assertThatThrownBy(() -> parser.parse("robot/robot-001/sensor/in"))
                    .isInstanceOf(UnsupportedMqttTopicException.class);
        }
    }

    @Nested
    @DisplayName("deviceId 위반")
    class DeviceIdViolation {

        @Test
        @DisplayName("deviceId segment 가 공백이면 예외를 던진다")
        void parse_blankDeviceId_throwsException() {
            assertThatThrownBy(() -> parser.parse("turtle//sensor/in"))
                    .isInstanceOf(UnsupportedMqttTopicException.class);
        }
    }

    @Nested
    @DisplayName("purpose 위반")
    class PurposeViolation {

        @Test
        @DisplayName("지원하지 않는 purpose 는 예외를 던진다")
        void parse_unknownPurpose_throwsException() {
            assertThatThrownBy(() -> parser.parse("turtle/robot-001/unknown/in"))
                    .isInstanceOf(UnsupportedMqttTopicException.class);
        }
    }

    @Nested
    @DisplayName("direction 위반")
    class DirectionViolation {

        @Test
        @DisplayName("direction 이 in 이 아니면 예외를 던진다")
        void parse_outDirection_throwsException() {
            assertThatThrownBy(() -> parser.parse("turtle/robot-001/sensor/out"))
                    .isInstanceOf(UnsupportedMqttTopicException.class);
        }
    }

    @Nested
    @DisplayName("null / blank 입력")
    class NullBlankInput {

        @Test
        @DisplayName("null topic 은 NullPointerException 을 던진다")
        void parse_nullTopic_throwsNpe() {
            assertThatThrownBy(() -> parser.parse(null))
                    .isInstanceOf(NullPointerException.class);
        }

        @Test
        @DisplayName("blank topic 은 UnsupportedMqttTopicException 을 던진다")
        void parse_blankTopic_throwsException() {
            assertThatThrownBy(() -> parser.parse("   "))
                    .isInstanceOf(UnsupportedMqttTopicException.class);
        }
    }
}
