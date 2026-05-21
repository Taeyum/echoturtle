package kr.echoturtle.mqttbridge.domain;

import java.util.Locale;
import java.util.Optional;

/**
 * eco-turtle MQTT 인바운드 토픽의 4번째 segment(channel) 분류.
 *
 * <p>토픽 패턴: {@code eco-turtle/{device_type}/{device_id}/{channel}}.</p>
 *
 * @since 2026-05-17
 */
public enum IotTopicChannel {

    /** 로봇 또는 쓰레기통 상태/생존 보고 — {@code .../status}. */
    STATUS,

    /** 도메인 이벤트 (쓰레기 감지, 사람 발견, 처리 상태 등) — {@code .../events}. */
    EVENTS,

    /** 로봇 오류 보고 — {@code eco-turtle/robots/{id}/errors}. */
    ERRORS;

    /**
     * wire 표현(소문자 문자열)을 반환한다.
     *
     * @return MQTT 토픽에서 사용하는 소문자 segment (예: {@code status}, {@code events}, {@code errors})
     */
    public String wireName() {
        return this.name().toLowerCase(Locale.ROOT);
    }

    /**
     * wire 표현 문자열로부터 {@link IotTopicChannel} 을 조회한다.
     *
     * <p>대소문자를 구분하지 않는다. 매핑되지 않는 값이면 빈 Optional 을 반환한다.</p>
     *
     * @param wireName MQTT 토픽 segment 문자열 (예: {@code status}, {@code events})
     * @return 매핑된 {@link IotTopicChannel}, 없으면 빈 Optional
     */
    public static Optional<IotTopicChannel> fromWireName(final String wireName) {
        if (wireName == null || wireName.isBlank()) {
            return Optional.empty();
        }
        for (IotTopicChannel channel : values()) {
            if (channel.wireName().equals(wireName.toLowerCase(Locale.ROOT))) {
                return Optional.of(channel);
            }
        }
        return Optional.empty();
    }
}
