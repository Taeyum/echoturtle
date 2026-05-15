package kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.parser;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.Objects;

/**
 * MQTT 토픽을 {@code eco-turtle/{device_type}/{device_id}/{channel}} 4-tier 계약으로 엄격히 파싱한다.
 *
 * <p>다음 5가지 조건을 순서대로 검증하며, 하나라도 위반하면 {@link UnsupportedMqttTopicException} 을 던진다.</p>
 * <ol>
 *   <li>topic 이 null·공백이 아닐 것</li>
 *   <li>segment 수가 정확히 4일 것</li>
 *   <li>1번째 segment 가 {@code eco-turtle} 일 것</li>
 *   <li>2번째 segment 가 {@link IotDeviceType} 에 속할 것 (robots / bins)</li>
 *   <li>3번째 segment(device_id) 가 공백이 아닐 것</li>
 *   <li>4번째 segment 가 {@link IotTopicChannel} 에 속할 것 (status / events / errors)</li>
 * </ol>
 *
 * @since 2026-05
 */
@Slf4j
@Component
public class MqttTopicParser {

    private static final String EXPECTED_ROOT = "eco-turtle";
    private static final int EXPECTED_TIER_COUNT = 4;

    /**
     * raw MQTT 토픽을 4-tier 레코드로 파싱한다.
     *
     * @param topic raw MQTT topic 문자열
     * @return 파싱된 {@link ParsedIotTopic}
     * @throws UnsupportedMqttTopicException 토픽이 계약을 위반할 경우
     */
    public ParsedIotTopic parse(final String topic) {
        Objects.requireNonNull(topic, "topic must not be null");

        if (topic.isBlank()) {
            throw new UnsupportedMqttTopicException(topic, "topic-blank");
        }

        final String[] tiers = topic.split("/");
        if (tiers.length != EXPECTED_TIER_COUNT) {
            throw new UnsupportedMqttTopicException(topic, "tier-count-not-4 actual=" + tiers.length);
        }

        if (!EXPECTED_ROOT.equals(tiers[0])) {
            throw new UnsupportedMqttTopicException(topic, "root-not-eco-turtle actual=" + tiers[0]);
        }

        final IotDeviceType deviceType;
        try {
            deviceType = IotDeviceType.valueOf(tiers[1].toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new UnsupportedMqttTopicException(topic, "unknown-device-type=" + tiers[1]);
        }

        final String deviceId = tiers[2];
        if (deviceId.isBlank()) {
            throw new UnsupportedMqttTopicException(topic, "deviceId-blank");
        }

        final IotTopicChannel channel;
        try {
            channel = IotTopicChannel.valueOf(tiers[3].toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new UnsupportedMqttTopicException(topic, "unknown-channel=" + tiers[3]);
        }

        return new ParsedIotTopic(deviceType, deviceId, channel);
    }
}
