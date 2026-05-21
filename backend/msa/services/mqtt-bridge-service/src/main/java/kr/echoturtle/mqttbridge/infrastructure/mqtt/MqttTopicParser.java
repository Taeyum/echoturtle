package kr.echoturtle.mqttbridge.infrastructure.mqtt;

import kr.echoturtle.mqttbridge.domain.IotDeviceType;
import kr.echoturtle.mqttbridge.domain.IotTopicChannel;
import kr.echoturtle.mqttbridge.domain.ParsedIotTopic;
import kr.echoturtle.mqttbridge.domain.TopicParseResult;
import org.springframework.stereotype.Component;

/**
 * MQTT 토픽을 {@code eco-turtle/{device_type}/{device_id}/{channel}} 4-tier 계약으로 파싱한다.
 *
 * <p>다음 조건을 순서대로 검증하며, 하나라도 위반하면 {@link TopicParseResult.Failure} 를 반환한다.
 * 예외 대신 Sealed Result 타입을 사용하여 호출자가 패턴 매칭으로 처리하도록 한다.
 * <ol>
 *   <li>segment 수가 정확히 4일 것</li>
 *   <li>1번째 segment 가 {@code eco-turtle} 일 것</li>
 *   <li>2번째 segment 가 {@link IotDeviceType} 에 속할 것 (robots / bins)</li>
 *   <li>3번째 segment(device_id) 가 공백이 아닐 것</li>
 *   <li>4번째 segment 가 {@link IotTopicChannel} 에 속할 것 (status / events / errors)</li>
 * </ol>
 * </p>
 *
 * @since 2026-05-17
 */
@Component
public class MqttTopicParser {

    private static final String EXPECTED_ROOT = "eco-turtle";
    private static final int EXPECTED_TIER_COUNT = 4;

    /**
     * raw MQTT 토픽을 4-tier 파싱 결과로 변환한다.
     *
     * <p>토픽이 null 이거나 계약을 위반하면 {@link TopicParseResult.Failure} 를 반환한다.
     * 정상 파싱 시 {@link TopicParseResult.Success} 를 반환한다.</p>
     *
     * @param topic raw MQTT topic 문자열
     * @return 파싱 결과 — {@link TopicParseResult.Success} 또는 {@link TopicParseResult.Failure}
     */
    public TopicParseResult parse(final String topic) {
        if (topic == null || topic.isBlank()) {
            return new TopicParseResult.Failure("topic-blank", "topic is null or blank");
        }

        final String[] tiers = topic.split("/");
        if (tiers.length != EXPECTED_TIER_COUNT) {
            return new TopicParseResult.Failure(
                    "tier-count-not-4",
                    "expected 4 tiers, actual=" + tiers.length + " topic=" + topic);
        }

        if (!EXPECTED_ROOT.equals(tiers[0])) {
            return new TopicParseResult.Failure(
                    "root-not-eco-turtle",
                    "expected 'eco-turtle', actual=" + tiers[0]);
        }

        final IotDeviceType deviceType = IotDeviceType.fromWireName(tiers[1])
                .orElse(null);
        if (deviceType == null) {
            return new TopicParseResult.Failure(
                    "unknown-device-type",
                    "unknown device type=" + tiers[1]);
        }

        final String deviceId = tiers[2];
        if (deviceId.isBlank()) {
            return new TopicParseResult.Failure("deviceId-blank", "deviceId segment is blank");
        }

        final IotTopicChannel channel = IotTopicChannel.fromWireName(tiers[3])
                .orElse(null);
        if (channel == null) {
            return new TopicParseResult.Failure(
                    "unknown-channel",
                    "unknown channel=" + tiers[3]);
        }

        return new TopicParseResult.Success(new ParsedIotTopic(deviceType, deviceId, channel));
    }
}
