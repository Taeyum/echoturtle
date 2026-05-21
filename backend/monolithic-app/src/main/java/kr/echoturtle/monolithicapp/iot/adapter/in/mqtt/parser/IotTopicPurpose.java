package kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.parser;

/**
 * IoT MQTT inbound topic 의 purpose(3번째 tier) 분류.
 *
 * <p>인바운드 허용 4종: {@code sensor / pose / status / ack}.</p>
 * <p>topic 패턴: {@code turtle/{deviceId}/{purpose}/in}</p>
 *
 * @since 2026-05
 */
public enum IotTopicPurpose {

    /** 쓰레기 검출 센서 데이터 — {@code turtle/{deviceId}/sensor/in}. */
    SENSOR,

    /** 로봇 3D 위치/자세 — {@code turtle/{deviceId}/pose/in}. */
    POSE,

    /** 로봇 운영 상태 — {@code turtle/{deviceId}/status/in}. */
    STATUS,

    /** 명령 응답 ACK — {@code turtle/{deviceId}/ack/in}. */
    ACK
}
