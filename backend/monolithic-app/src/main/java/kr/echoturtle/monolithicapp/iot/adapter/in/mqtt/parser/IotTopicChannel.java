package kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.parser;

/**
 * Eco Turtle MQTT 인바운드 토픽의 4번째 segment(channel) 분류.
 *
 * <p>토픽 패턴: {@code eco-turtle/{device_type}/{device_id}/{channel}}.</p>
 * <p>device_type 은 {@link IotDeviceType} 으로 분류한다.</p>
 *
 * @since 2026-05
 */
public enum IotTopicChannel {

    /** 로봇 또는 쓰레기통 상태/생존 보고 — {@code eco-turtle/{type}/{id}/status}. */
    STATUS,

    /** 도메인 이벤트 (쓰레기 감지, 사람 발견, 처리 상태, 쓰레기통 버튼 등) — {@code .../events}. */
    EVENTS,

    /** 로봇 오류 보고 — {@code eco-turtle/robots/{id}/errors}. */
    ERRORS
}
