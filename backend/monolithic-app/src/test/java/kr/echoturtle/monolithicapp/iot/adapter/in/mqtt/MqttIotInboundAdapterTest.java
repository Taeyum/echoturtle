package kr.echoturtle.monolithicapp.iot.adapter.in.mqtt;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * MqttIotInboundAdapter 단위 테스트.
 */
@DisplayName("MqttIotInboundAdapter")
class MqttIotInboundAdapterTest {

    @Nested
    @DisplayName("extractDeviceId — topic 에서 deviceId 추출")
    class ExtractDeviceId {

        @Test
        @DisplayName("정상 3-tier topic 에서 deviceId 를 올바르게 추출한다")
        void extract_normalTopic_returnsDeviceId() {
            // given
            final String topic = "turtle/robot-rt-001/sensor/in";

            // when
            final String deviceId = MqttIotInboundAdapter.extractDeviceId(topic);

            // then
            assertThat(deviceId).isEqualTo("robot-rt-001");
        }

        @ParameterizedTest
        @DisplayName("4종 수신 토픽 모두에서 deviceId 를 올바르게 추출한다")
        @ValueSource(strings = {
                "turtle/mari/sensor/in",
                "turtle/mari/pose/in",
                "turtle/mari/status/in",
                "turtle/mari/ack/in"
        })
        void extract_allFourTopics_returnsCorrectDeviceId(final String topic) {
            // when
            final String deviceId = MqttIotInboundAdapter.extractDeviceId(topic);

            // then
            assertThat(deviceId).isEqualTo("mari");
        }

        @Test
        @DisplayName("segment 가 2개 미만인 topic 은 'unknown' 을 반환한다")
        void extract_shortTopic_returnsUnknown() {
            // given
            final String topic = "turtle";

            // when
            final String deviceId = MqttIotInboundAdapter.extractDeviceId(topic);

            // then
            assertThat(deviceId).isEqualTo("unknown");
        }

        @Test
        @DisplayName("빈 문자열 topic 은 'unknown' 을 반환한다")
        void extract_emptyTopic_returnsUnknown() {
            // when
            final String deviceId = MqttIotInboundAdapter.extractDeviceId("");

            // then
            assertThat(deviceId).isEqualTo("unknown");
        }
    }
}
