package kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.parser;

/**
 * MQTT 토픽 파싱 결과.
 *
 * <p>토픽 패턴: {@code eco-turtle/{device_type}/{device_id}/{channel}}.</p>
 *
 * @param deviceType 장치 유형 (2번째 segment) — robots / bins
 * @param deviceId   장치 식별자 (3번째 segment) — turtle_small_001, bin_001 등
 * @param channel    채널 (4번째 segment) — status / events / errors
 * @since 2026-05
 */
public record ParsedIotTopic(
        IotDeviceType deviceType,
        String deviceId,
        IotTopicChannel channel
) {
}
