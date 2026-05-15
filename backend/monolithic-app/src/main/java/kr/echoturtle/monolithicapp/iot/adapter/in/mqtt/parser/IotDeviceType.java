package kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.parser;

/**
 * Eco Turtle MQTT 인바운드 토픽의 2번째 segment(device_type) 분류.
 *
 * <p>토픽 패턴: {@code eco-turtle/{device_type}/{device_id}/{channel}}.</p>
 *
 * @since 2026-05
 */
public enum IotDeviceType {

    /** 로봇 (작은 거북이, 두리, 큰 거북이 등) — {@code eco-turtle/robots/...}. */
    ROBOTS,

    /** 스마트 쓰레기통 — {@code eco-turtle/bins/...}. */
    BINS
}
