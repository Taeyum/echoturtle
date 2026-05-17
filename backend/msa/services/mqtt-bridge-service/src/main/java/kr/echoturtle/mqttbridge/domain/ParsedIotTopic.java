package kr.echoturtle.mqttbridge.domain;

/**
 * MQTT 토픽 파싱 결과.
 *
 * <p>토픽 패턴: {@code eco-turtle/{device_type}/{device_id}/{channel}}.</p>
 *
 * @param deviceType 장치 유형 (2번째 segment) — ROBOTS / BINS
 * @param deviceId   장치 식별자 (3번째 segment) — turtle_small_001, bin_001 등
 * @param channel    채널 (4번째 segment) — STATUS / EVENTS / ERRORS
 * @since 2026-05-17
 */
public record ParsedIotTopic(
        IotDeviceType deviceType,
        String deviceId,
        IotTopicChannel channel
) {
}
