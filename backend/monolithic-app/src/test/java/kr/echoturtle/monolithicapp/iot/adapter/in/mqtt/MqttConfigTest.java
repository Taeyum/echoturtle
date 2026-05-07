package kr.echoturtle.monolithicapp.iot.adapter.in.mqtt;

import kr.echoturtle.monolithicapp.iot.config.IotMqttProperties;
import org.eclipse.paho.mqttv5.client.MqttConnectionOptions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * MqttConfig 단위 테스트 — stable clientId 정책 및 sessionExpiryInterval 옵션 적용을 검증한다.
 */
@DisplayName("MqttConfig")
class MqttConfigTest {

    // ──────────────────────────────────────────────────────────────
    // resolveInstanceId 정적 메서드 테스트
    // ──────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("resolveInstanceId — instanceId 결정 로직")
    class ResolveInstanceId {

        @Test
        @DisplayName("clientInstanceId 가 설정되어 있으면 해당 값을 그대로 반환한다")
        void resolve_givenExplicitId_returnsExplicitId() {
            // given
            final String instanceId = "turtle-be-pod-0";

            // when
            final String result = MqttConfig.resolveInstanceId(instanceId);

            // then
            assertThat(result).isEqualTo("turtle-be-pod-0");
        }

        @Test
        @DisplayName("clientInstanceId 가 null 이면 호스트명으로 fallback 한다")
        void resolve_givenNull_fallsBackToHostname() {
            // when
            final String result = MqttConfig.resolveInstanceId(null);

            // then — 비어 있지 않고 non-null 이면 hostname fallback 성공
            assertThat(result).isNotBlank();
        }

        @Test
        @DisplayName("clientInstanceId 가 공백 문자열이면 호스트명으로 fallback 한다")
        void resolve_givenBlank_fallsBackToHostname() {
            // when
            final String result = MqttConfig.resolveInstanceId("   ");

            // then
            assertThat(result).isNotBlank();
        }

        @Test
        @DisplayName("clientInstanceId 가 빈 문자열이면 호스트명으로 fallback 한다")
        void resolve_givenEmpty_fallsBackToHostname() {
            // when
            final String result = MqttConfig.resolveInstanceId("");

            // then
            assertThat(result).isNotBlank();
        }

        @Test
        @DisplayName("동일 instanceId 로 두 번 호출해도 같은 값을 반환한다 — stable 보장")
        void resolve_calledTwiceWithSameId_returnsSameValue() {
            // given
            final String instanceId = "stable-id";

            // when
            final String first = MqttConfig.resolveInstanceId(instanceId);
            final String second = MqttConfig.resolveInstanceId(instanceId);

            // then
            assertThat(first).isEqualTo(second);
        }
    }

    // ──────────────────────────────────────────────────────────────
    // mqttConnectionOptions Bean 테스트 (설정값 반영 검증)
    // ──────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("mqttConnectionOptions — sessionExpiryInterval 옵션 적용")
    class MqttConnectionOptionsTest {

        private IotMqttProperties buildProperties(final int sessionExpirySeconds) {
            return new IotMqttProperties(
                    "tcp://localhost:1883",
                    "user",
                    "secret",
                    "turtle-be",
                    "pod-0",
                    sessionExpirySeconds,
                    1,
                    30,
                    false,
                    true,
                    30
            );
        }

        @Test
        @DisplayName("sessionExpiryIntervalSeconds 86400 설정 시 연결 옵션에 86400L 이 적용된다")
        void options_sessionExpiry86400_appliedToConnectionOptions() {
            // given
            final MqttConfig config = new MqttConfig(buildProperties(86400));

            // when
            final MqttConnectionOptions options = config.mqttConnectionOptions();

            // then
            assertThat(options.getSessionExpiryInterval()).isEqualTo(86400L);
        }

        @Test
        @DisplayName("cleanStart=false 로 설정 시 persistent session 옵션이 유지된다")
        void options_cleanStartFalse_persistentSession() {
            // given
            final MqttConfig config = new MqttConfig(buildProperties(86400));

            // when
            final MqttConnectionOptions options = config.mqttConnectionOptions();

            // then
            assertThat(options.isCleanStart()).isFalse();
        }

        @Test
        @DisplayName("sessionExpiryIntervalSeconds 가 1 (최소) 이어도 연결 옵션에 정상 적용된다")
        void options_sessionExpiry1_appliedToConnectionOptions() {
            // given
            final MqttConfig config = new MqttConfig(buildProperties(1));

            // when
            final MqttConnectionOptions options = config.mqttConnectionOptions();

            // then
            assertThat(options.getSessionExpiryInterval()).isEqualTo(1L);
        }
    }

    // ──────────────────────────────────────────────────────────────
    // clientId 조합 규칙 — prefix + resolveInstanceId 결합 검증
    // ──────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("clientId 조합 규칙 — prefix + instanceId")
    class ClientIdCombinationTest {

        @Test
        @DisplayName("prefix 와 instanceId 를 '-' 로 결합하면 stable clientId 가 된다")
        void clientId_prefixAndInstanceId_combined() {
            // given
            final String prefix = "turtle-be";
            final String instanceId = "pod-0";

            // when
            final String clientId = prefix + "-" + MqttConfig.resolveInstanceId(instanceId);

            // then
            assertThat(clientId).isEqualTo("turtle-be-pod-0");
        }

        @Test
        @DisplayName("동일 instanceId 로 두 번 조합해도 같은 clientId 가 된다 — stable 보장")
        void clientId_sameInstanceId_sameResult() {
            // given
            final String prefix = "turtle-be";
            final String instanceId = "pod-0";

            // when
            final String id1 = prefix + "-" + MqttConfig.resolveInstanceId(instanceId);
            final String id2 = prefix + "-" + MqttConfig.resolveInstanceId(instanceId);

            // then
            assertThat(id1).isEqualTo(id2);
        }

        @Test
        @DisplayName("instanceId 가 null 이면 prefix-hostname 형식이 된다")
        void clientId_nullInstanceId_hostnameBasedFormat() {
            // given
            final String prefix = "turtle-be";

            // when
            final String clientId = prefix + "-" + MqttConfig.resolveInstanceId(null);

            // then — prefix- 로 시작하고 suffix 가 비어있지 않아야 함
            assertThat(clientId).startsWith("turtle-be-");
            assertThat(clientId).isNotEqualTo("turtle-be-");
        }

        @Test
        @DisplayName("instanceId 가 UUID 형식이면 재기동 전후로 다른 clientId 가 생성된다 — 기존 문제 재현")
        void clientId_uuidInstanceId_unstable() {
            // given — 기존 UUID 방식
            final String prefix = "turtle-be";
            final java.util.UUID uuid1 = java.util.UUID.randomUUID();
            final java.util.UUID uuid2 = java.util.UUID.randomUUID();

            // when
            final String id1 = prefix + "-" + uuid1;
            final String id2 = prefix + "-" + uuid2;

            // then — UUID 방식에서는 두 값이 달라 persistent session 재사용 불가
            assertThat(id1).isNotEqualTo(id2);
        }
    }
}
