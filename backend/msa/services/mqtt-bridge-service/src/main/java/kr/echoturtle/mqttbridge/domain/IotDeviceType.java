package kr.echoturtle.mqttbridge.domain;

import java.util.Locale;
import java.util.Optional;

/**
 * eco-turtle MQTT 인바운드 토픽의 2번째 segment(device_type) 분류.
 *
 * <p>토픽 패턴: {@code eco-turtle/{device_type}/{device_id}/{channel}}.</p>
 *
 * @since 2026-05-17
 */
public enum IotDeviceType {

    /** 로봇 — {@code eco-turtle/robots/...}. */
    ROBOTS,

    /** 스마트 쓰레기통 — {@code eco-turtle/bins/...}. */
    BINS;

    /**
     * wire 표현(소문자 문자열)을 반환한다.
     *
     * @return MQTT 토픽에서 사용하는 소문자 segment (예: {@code robots}, {@code bins})
     */
    public String wireName() {
        return this.name().toLowerCase(Locale.ROOT);
    }

    /**
     * wire 표현 문자열로부터 {@link IotDeviceType} 을 조회한다.
     *
     * <p>대소문자를 구분하지 않는다. 매핑되지 않는 값이면 빈 Optional 을 반환한다.</p>
     *
     * @param wireName MQTT 토픽 segment 문자열 (예: {@code robots}, {@code bins})
     * @return 매핑된 {@link IotDeviceType}, 없으면 빈 Optional
     */
    public static Optional<IotDeviceType> fromWireName(final String wireName) {
        if (wireName == null || wireName.isBlank()) {
            return Optional.empty();
        }
        for (IotDeviceType type : values()) {
            if (type.wireName().equals(wireName.toLowerCase(Locale.ROOT))) {
                return Optional.of(type);
            }
        }
        return Optional.empty();
    }
}
