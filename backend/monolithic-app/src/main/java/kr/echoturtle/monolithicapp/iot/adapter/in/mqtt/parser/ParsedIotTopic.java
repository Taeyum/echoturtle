package kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.parser;

/**
 * MQTT topic 의 4-tier 파싱 결과를 보관한다.
 *
 * <p>topic 패턴: {@code turtle/{deviceId}/{purpose}/{direction}}</p>
 *
 * @param deviceId  Jetson device 식별자 (2번째 tier)
 * @param purpose   sensor/pose/status/ack 중 하나 (3번째 tier)
 * @param direction 방향 문자열 — 현재는 {@code in} 만 허용 (4번째 tier)
 * @since 2026-05
 */
public record ParsedIotTopic(
        String deviceId,
        IotTopicPurpose purpose,
        String direction
) {
}
