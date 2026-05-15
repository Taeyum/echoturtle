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
 * <p>하드웨어팀 명세 {@code eco-turtle/{device_type}/{device_id}/{channel}} 4-tier 계약을 검증한다.
 * Happy 5 + Negative/Edge 8+ 케이스로 5조건 완전 검증.</p>
 */
@DisplayName("MqttTopicParser")
class MqttTopicParserTest {

    private MqttTopicParser parser;

    @BeforeEach
    void setUp() {
        this.parser = new MqttTopicParser();
    }

    // -------------------------------------------------------------------------
    // Happy Path — 5 채널 모두 검증
    // -------------------------------------------------------------------------

    @Nested
    @DisplayName("정상 파싱")
    class HappyPath {

        @Test
        @DisplayName("robots/status 토픽을 올바르게 파싱한다")
        void parse_robotStatusTopic_returnsParsedResult() {
            final ParsedIotTopic result = parser.parse("eco-turtle/robots/turtle_small_001/status");

            assertThat(result.deviceType()).isEqualTo(IotDeviceType.ROBOTS);
            assertThat(result.deviceId()).isEqualTo("turtle_small_001");
            assertThat(result.channel()).isEqualTo(IotTopicChannel.STATUS);
        }

        @Test
        @DisplayName("robots/events 토픽을 올바르게 파싱한다")
        void parse_robotEventsTopic_returnsParsedResult() {
            final ParsedIotTopic result = parser.parse("eco-turtle/robots/turtle_big_001/events");

            assertThat(result.deviceType()).isEqualTo(IotDeviceType.ROBOTS);
            assertThat(result.deviceId()).isEqualTo("turtle_big_001");
            assertThat(result.channel()).isEqualTo(IotTopicChannel.EVENTS);
        }

        @Test
        @DisplayName("robots/errors 토픽을 올바르게 파싱한다")
        void parse_robotErrorsTopic_returnsParsedResult() {
            final ParsedIotTopic result = parser.parse("eco-turtle/robots/turtle_duri_001/errors");

            assertThat(result.deviceType()).isEqualTo(IotDeviceType.ROBOTS);
            assertThat(result.channel()).isEqualTo(IotTopicChannel.ERRORS);
        }

        @Test
        @DisplayName("bins/status 토픽을 올바르게 파싱한다")
        void parse_binStatusTopic_returnsParsedResult() {
            final ParsedIotTopic result = parser.parse("eco-turtle/bins/bin_001/status");

            assertThat(result.deviceType()).isEqualTo(IotDeviceType.BINS);
            assertThat(result.deviceId()).isEqualTo("bin_001");
            assertThat(result.channel()).isEqualTo(IotTopicChannel.STATUS);
        }

        @Test
        @DisplayName("bins/events 토픽을 올바르게 파싱한다")
        void parse_binEventsTopic_returnsParsedResult() {
            final ParsedIotTopic result = parser.parse("eco-turtle/bins/bin_001/events");

            assertThat(result.deviceType()).isEqualTo(IotDeviceType.BINS);
            assertThat(result.deviceId()).isEqualTo("bin_001");
            assertThat(result.channel()).isEqualTo(IotTopicChannel.EVENTS);
        }
    }

    // -------------------------------------------------------------------------
    // Negative / Edge
    // -------------------------------------------------------------------------

    @Nested
    @DisplayName("tier 수 위반")
    class TierCountViolation {

        @ParameterizedTest
        @DisplayName("segment 가 4가 아닌 토픽은 예외를 던진다")
        @ValueSource(strings = {
                "eco-turtle/robots/turtle_small_001",                // 3-tier
                "eco-turtle/robots/turtle_small_001/events/extra",   // 5-tier
                "eco-turtle"                                          // 1-tier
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
        @DisplayName("root 가 eco-turtle 이 아니면 예외를 던진다")
        void parse_wrongRoot_throwsException() {
            assertThatThrownBy(() -> parser.parse("turtle/robots/turtle_small_001/events"))
                    .isInstanceOf(UnsupportedMqttTopicException.class);
        }
    }

    @Nested
    @DisplayName("device_type 위반")
    class DeviceTypeViolation {

        @Test
        @DisplayName("지원하지 않는 device_type 은 예외를 던진다")
        void parse_unknownDeviceType_throwsException() {
            assertThatThrownBy(() -> parser.parse("eco-turtle/drones/drone_001/status"))
                    .isInstanceOf(UnsupportedMqttTopicException.class);
        }
    }

    @Nested
    @DisplayName("deviceId 위반")
    class DeviceIdViolation {

        @Test
        @DisplayName("deviceId segment 가 공백이면 예외를 던진다")
        void parse_blankDeviceId_throwsException() {
            assertThatThrownBy(() -> parser.parse("eco-turtle/robots//events"))
                    .isInstanceOf(UnsupportedMqttTopicException.class);
        }
    }

    @Nested
    @DisplayName("channel 위반")
    class ChannelViolation {

        @Test
        @DisplayName("지원하지 않는 channel 은 예외를 던진다 (예: commands 는 outbound 라 inbound 파서에서 거부)")
        void parse_unknownChannel_throwsException() {
            assertThatThrownBy(() -> parser.parse("eco-turtle/robots/turtle_small_001/commands"))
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
